package de.ericz.worldclockv2.ui.settings

import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.StateRestorationTester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.BackupService
import de.ericz.worldclockv2.data.BackupServiceTest
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.PrefKeys
import de.ericz.worldclockv2.data.Settings
import de.ericz.worldclockv2.data.ThemeMode
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.model.AppBackup
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.favorites
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.tokyo
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.shell.LocalModals
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class BackupTilesTest {
    private val dialogs = FakeFileDialogs()
    private val file = Uri.parse("content://files/backup.json")
    private lateinit var provider: BackupServiceTest.FileProvider
    private lateinit var view: View
    private var restores = 0
    private var onRestored = {}

    @Before
    fun setUp() {
        provider = Robolectric.setupContentProvider(BackupServiceTest.FileProvider::class.java, "files")
    }

    @Composable
    private fun Page() = CompositionLocalProvider(LocalActivityResultRegistryOwner provides dialogs) {
        view = LocalView.current
        SettingsPage(
            state = rememberSettingsPageState(),
            onShowAbout = {},
            onShowWidgetSettings = {},
            onRestored = {
                restores++
                onRestored()
            },
        )
    }

    private fun AndroidComposeUiTest<ComponentActivity>.showPage(app: TestApp = TestApp(this)): TestApp {
        setAppContent(app) { Page() }
        return app
    }

    private fun AndroidComposeUiTest<ComponentActivity>.tap(tile: String) {
        onNodeWithText(tile).performScrollTo().performClick()
        waitForIdle()
    }

    private fun AndroidComposeUiTest<ComponentActivity>.answer(answer: FakeFileDialogs.() -> Unit) {
        runOnUiThread { dialogs.answer() }
        waitForIdle()
    }

    /** A dialog with this [title], which is that of the tile as well, and [text]. */
    private fun AndroidComposeUiTest<ComponentActivity>.assertMessage(title: String, text: String) {
        onNode(hasText(title) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        onNodeWithText(text, substring = true).assertIsDisplayed()
    }

    private val TestApp.isExportPending get() = "flutter.${BackupService.EXPORT_PENDING}" in stored.values

    private fun backup(settings: Settings = Settings(), favorites: List<City> = listOf(City.Berlin)) =
        AppBackup("1.14.0", Instant.parse("2026-12-14T00:00:00Z"), favorites, 0, emptyList(), settings)

    @Test
    fun `exports a backup and shows confirmation`() = uiTest {
        val app = showPage(TestApp(this, preferences = favorites(tokyo, City.Berlin)))
        onNodeWithText("Export backup")
            .assertTextEquals("Export backup", "Save cities and settings as a JSON file")
        tap("Export backup")
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(view).lastHapticFeedbackPerformed())
        val intent = dialogs.intents.single()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
        assertEquals(setOf(Intent.CATEGORY_OPENABLE), intent.categories)
        assertEquals("application/json", intent.type)
        assertEquals("world-clock-backup-2026-10-03.json", intent.getStringExtra(Intent.EXTRA_TITLE))
        assertTrue("noted in case Android ends the app", app.isExportPending)

        answer { choose(file) }
        onNodeWithText("Backup exported").assertIsDisplayed()
        val exported = AppBackup.fromJsonString(provider.content.decodeToString())
        assertEquals(listOf(tokyo, City.Berlin), exported.favorites)
        assertFalse(app.isExportPending)
    }

    @Test
    fun `a second tap while the save dialog is open does nothing`() = uiTest {
        showPage()
        tap("Export backup")
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        tap("Export backup")
        tap("Import backup")
        assertEquals(1, dialogs.intents.size)
        assertEquals(HapticFeedbackConstants.LONG_PRESS, shadowOf(view).lastHapticFeedbackPerformed())
        onNodeWithText("Could not export the backup.").assertDoesNotExist()

        answer { choose(file) }
        onNodeWithText("Backup exported").assertIsDisplayed()
        // The message covers the end of the page.
        mainClock.advanceTimeBy(5_000)
        onNodeWithText("Backup exported").assertDoesNotExist()
        tap("Import backup")
        assertEquals(2, dialogs.intents.size)
    }

    @Test
    fun `nothing happens after a canceled dialog`() = uiTest {
        val app = showPage()
        tap("Export backup")
        answer { cancel() }
        onNodeWithText("Backup exported").assertDoesNotExist()
        onNodeWithText("OK").assertDoesNotExist()
        assertFalse(app.isExportPending)

        tap("Import backup")
        answer { cancel() }
        onNodeWithText("Restore backup?").assertDoesNotExist()
        onNodeWithText("OK").assertDoesNotExist()
    }

    @Test
    fun `tells when a backup could not be exported`() = uiTest {
        val app = showPage()
        dialogs.areMissing = true
        tap("Export backup")
        assertMessage("Export backup", "Could not export the backup.")
        assertFalse(app.isExportPending)
        onNodeWithText("OK").performClick()

        dialogs.areMissing = false
        tap("Export backup")
        answer { answer(resultCode = 1, data = null) }
        onNodeWithText("Could not export the backup.").assertIsDisplayed()
        onNodeWithText("OK").performClick()

        provider.isGone = true
        tap("Export backup")
        answer { choose(file) }
        onNodeWithText("Could not export the backup.").assertIsDisplayed()
        assertFalse(app.isExportPending)
    }

    @Test
    fun `imports a backup after confirmation and updates settings`() = uiTest {
        val restored = Settings(
            themeMode = ThemeMode.Dark, useFahrenheit = true, wttrServer = "https://restored.example.org",
        )
        provider.content = backup(restored).toJsonString().encodeToByteArray()
        val app = showPage()
        onNodeWithText("Import backup")
            .assertTextEquals("Import backup", "Restore cities and settings from a JSON file")
        tap("Import backup")
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, shadowOf(view).lastHapticFeedbackPerformed())
        val intent = dialogs.intents.single()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertEquals(setOf(Intent.CATEGORY_OPENABLE), intent.categories)
        assertEquals("*/*", intent.type)
        assertFalse(intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))

        answer { choose(file) }
        onNodeWithText("Restore backup?").assertIsDisplayed()
        onNodeWithText("Your cities: 1\nCustom cities: 0", substring = true).assertIsDisplayed()
        onNodeWithText("The wttr.in server changes to https://restored.example.org.", substring = true)
            .assertIsDisplayed()
        onNodeWithText("\n\nCities chosen for single widgets are not part of a backup.", substring = true)
            .assertIsDisplayed()
        assertEquals(0, restores)
        assertEquals(Settings(), app.container.settings.settings.value)

        onNodeWithText("Restore").performClick()
        waitForIdle()
        assertEquals(1, restores)
        assertEquals(restored, app.container.settings.settings.value)
        onNodeWithText("Backup restored").assertIsDisplayed()
        onNode(hasSetTextAction()).assertTextContains("https://restored.example.org")
    }

    @Test
    fun `the server of a restored backup is asked at once`() = uiTest {
        provider.content = backup(Settings(wttrServer = "https://restored.example.org")).toJsonString()
            .encodeToByteArray()
        val app = showPage(TestApp(this, wttr = FakeWttr(status = 503)))
        val request = WeatherRequest("https://restored.example.org", "Berlin")
        val weather = app.container.weather
        weather.current(request)
        assertNotNull(weather.recentServerFailure(request))
        onRestored = { assertNull("before the clocks start anew", weather.recentServerFailure(request)) }

        tap("Import backup")
        answer { choose(file) }
        assertNotNull("not before it is restored", weather.recentServerFailure(request))
        onNodeWithText("Restore").performClick()
        waitForIdle()
        assertEquals(1, restores)
    }

    @Test
    fun `a backup is not restored without confirmation`() = uiTest {
        provider.content = backup(Settings(useFahrenheit = true)).toJsonString().encodeToByteArray()
        val app = showPage()
        tap("Import backup")
        answer { choose(file) }
        onNodeWithText("server changes", substring = true).assertDoesNotExist()
        onNodeWithText(
            "Your cities: 1\nCustom cities: 0\n\nCities chosen for single widgets are not part of a backup.",
            substring = true,
        ).assertIsDisplayed()
        onNodeWithText("Cancel").performClick()
        waitForIdle()
        onNodeWithText("Restore backup?").assertDoesNotExist()
        assertEquals(Settings(), app.container.settings.settings.value)
        assertEquals(0, restores)

        // Also not when a tap on a home screen widget closes the question.
        tap("Import backup")
        answer { choose(file) }
        onNodeWithText("Restore backup?").assertIsDisplayed()
        runOnUiThread { app.modals.dismissAll() }
        waitForIdle()
        onNodeWithText("Restore backup?").assertDoesNotExist()
        assertEquals(0, restores)
    }

    @Test
    fun `tells when a backup could not be restored`() = uiTest {
        provider.content = backup().toJsonString().encodeToByteArray()
        val app = showPage()
        app.stored.failing = "flutter.${CityRepository.FAVORITES}"
        tap("Import backup")
        answer { choose(file) }
        onNodeWithText("Restore").performClick()
        waitForIdle()
        assertMessage("Import backup", "Could not restore the backup.")
        onNodeWithText("Backup restored").assertDoesNotExist()
        assertEquals(0, restores)
    }

    @Test
    fun `the question stays above the pages until everything is stored`() = uiTest {
        provider.content =
            backup(Settings(wttrServer = "https://restored.example.org")).toJsonString().encodeToByteArray()
        val app = showPage()
        tap("Import backup")
        answer { choose(file) }
        val moments = mutableListOf<String>()
        app.stored.onChange = { keys ->
            // Storing takes a while, in which the page goes on.
            mainClock.advanceTimeBy(100)
            val texts = onAllNodes(hasAnyAncestor(isDialog()) and hasText("server changes", substring = true))
            for (key in keys) moments += "$key: ${texts.fetchSemanticsNodes().size} question, $restores restores"
        }
        onNodeWithText("Restore").performClick()
        waitForIdle()
        for (key in listOf(CityRepository.FAVORITES, CityRepository.CUSTOM_CITIES, PrefKeys.WTTR_SERVER)) {
            val moment = "flutter.$key: 1 question, 0 restores"
            assertTrue("$moment in $moments", moment in moments)
        }
        onNodeWithText("Restore backup?").assertDoesNotExist()
        assertEquals(1, restores)
    }

    @Test
    fun `the whole question can be read on a small screen with large letters`() =
        uiTest(Screen.Narrow, fontScale = 2f) {
            provider.content =
                backup(Settings(wttrServer = "https://restored.example.org")).toJsonString().encodeToByteArray()
            showPage()
            tap("Import backup")
            answer { choose(file) }
            val text = onNodeWithText("The wttr.in server changes", substring = true)
            fun range() = text.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            assertTrue("${range().maxValue()}", range().maxValue() > 0)
            repeat(10) { text.performTouchInput { swipeUp() } }
            waitForIdle()
            assertEquals("at the end", range().maxValue(), range().value(), 0f)
        }

    @Test
    fun `shows an error dialog for an unsupported backup schema version`() = uiTest {
        val newer = """{"format":"${AppBackup.FORMAT_ID}","schemaVersion":99,"data":{}}"""
        provider.content = newer.encodeToByteArray()
        showPage()
        tap("Import backup")
        answer { choose(file) }
        assertMessage("Import backup", "schema v99")
    }

    @Test
    fun `tells a file that is no backup from one that cannot be read`() = uiTest {
        showPage()
        val otherJson = "{}".encodeToByteArray()
        val brokenJson = """{"format":"${AppBackup.FORMAT_ID}",""".encodeToByteArray()
        val notUtf8 = byteArrayOf('{'.code.toByte(), 0xC3.toByte(), 0x28, '}'.code.toByte())
        val tooLarge = ByteArray(BackupService.MAX_BACKUP_BYTES + 1) { ' '.code.toByte() }
        for (content in listOf(otherJson, brokenJson, notUtf8, tooLarge)) {
            provider.content = content
            tap("Import backup")
            answer { choose(file) }
            assertMessage("Import backup", "The selected file is not a valid World Clock backup.")
            onNodeWithText("OK").performClick()
        }

        provider.isGone = true
        tap("Import backup")
        answer { choose(file) }
        assertMessage("Import backup", "Could not read the backup file.")
    }

    @Test
    fun `offers all files, as a backup may have lost its ending`() {
        val intent = OpenFile.createIntent(ApplicationProvider.getApplicationContext(), Unit)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertEquals(setOf(Intent.CATEGORY_OPENABLE), intent.categories)
        assertEquals("*/*", intent.type)
        assertFalse(intent.hasExtra(Intent.EXTRA_MIME_TYPES))
    }

    @Test
    fun `an export is reported at the next start if Android ended the app meanwhile`() = uiTest {
        val app = TestApp(this)
        val tester = StateRestorationTester(this)
        tester.setContent {
            CompositionLocalProvider(
                LocalAppContainer provides app.container,
                LocalModals provides app.modals,
            ) {
                WorldClockTheme(Settings()) {
                    InterruptedExportReport()
                    Page()
                }
            }
        }
        val report = "The app was closed during the last export"
        onNodeWithText(report, substring = true).assertDoesNotExist()
        tap("Export backup")
        assertTrue(app.isExportPending)

        tester.emulateSaveAndRestore()
        assertMessage("Export backup", report)
        assertFalse(app.isExportPending)
        // The answer comes too late, but must not end the app.
        answer { choose(file) }
        onNodeWithText("Backup exported").assertDoesNotExist()
        assertEquals(0, provider.content.size)

        onNodeWithText("OK").performClick()
        onNodeWithText(report, substring = true).assertDoesNotExist()
        tester.emulateSaveAndRestore()
        onNodeWithText(report, substring = true).assertDoesNotExist()
    }
}
