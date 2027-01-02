import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) file.inputStream().use(::load)
}
val hasReleaseKey = keystoreProperties.containsKey("storeFile")

android {
    namespace = "de.ericz.worldclockv2"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "de.ericz.worldclockv2"
        minSdk = 24
        targetSdk = 36
        versionCode = 100
        versionName = "2.0.0-beta.1"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isCrunchPngs = false
            signingConfig = signingConfigs.getByName(if (hasReleaseKey) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en", "de", "es", "fr", "pt")
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    splits {
        abi {
            // The published APK is for arm64 only: -Parm64Only. Bundles ignore this.
            isEnable = providers.gradleProperty("arm64Only").isPresent
            reset()
            include("arm64-v8a")
        }
    }

    bundle {
        // Every install from Play has all languages, as with Flutter, so the
        // app language can be changed offline.
        language.enableSplit = false
    }

    packaging {
        jniLibs.keepDebugSymbols += "**/*.so"
        resources.excludes += listOf("META-INF/*.version", "kotlin/**", "DebugProbesKt.bin")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkReleaseBuilds = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

/**
 * Packages the data files and flags that the Flutter app bundles, so both
 * apps are built from the same city list, time zone rules and flags.
 */
abstract class FlutterAssetsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val flags: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val data: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        files.sync {
            from(flags) { include("*.webp"); into("flags") }
            from(data) { into("data") }
            into(output)
        }
    }
}

val flutterAssets = rootProject.layout.projectDirectory.dir("../assets")
val packageFlutterAssets = tasks.register<FlutterAssetsTask>("packageFlutterAssets") {
    flags = flutterAssets.dir("flags")
    data.from(
        flutterAssets.file("data/cities.json"),
        flutterAssets.file("data/country_zones.json"),
        flutterAssets.file("data/timezones.tzf"),
    )
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(packageFlutterAssets, FlutterAssetsTask::output)
    }
}

/** The tests compare the app with these files, so they have to run again when one of them changes. */
tasks.withType<Test>().configureEach {
    val flutter = rootProject.layout.projectDirectory.dir("..")
    inputs.files(
        flutter.dir("lib/l10n"),
        flutter.file("lib/data/place_names.g.dart"),
        flutter.dir("android/app/src/main"),
        flutter.dir("fonts"),
    ).withPropertyName("flutterSources").withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
