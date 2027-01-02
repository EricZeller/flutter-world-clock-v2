package de.ericz.worldclockv2.ui.cities

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.Screen
import de.ericz.worldclockv2.testing.TestApp
import de.ericz.worldclockv2.testing.resourcesIn
import de.ericz.worldclockv2.testing.setAppContent
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.testing.uiTest
import de.ericz.worldclockv2.ui.number
import kotlin.math.abs
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compares where everything is in both dialogs with the Flutter app, on phones, a tablet and in
 * landscape, with and without the keyboard and with large fonts.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DialogLayoutTest {
    private val reference = LogicReference.load("dialogs_layout")
    private val screens = mapOf(
        "phone" to Screen.Phone,
        "narrow" to Screen.Narrow,
        "landscape" to Screen.Landscape,
        "medium" to Screen.Medium,
        "tablet" to Screen.Tablet,
    )
    private val differences = mutableListOf<String>()

    /**
     * Flutter's dialog follows the keyboard a bit later. It scrolls to the text for the last time when it
     * is not at its place yet, so the text stays half covered until something is typed.
     */
    private val unsettled = setOf("narrow en x 1.0 after 'keyboard'")

    @Test
    fun `the dialog for custom cities is laid out as in the Flutter app`() {
        for (layout in reference.list("custom city")) {
            val (device, language, scale, steps) = layout.jsonArray
            uiTest(screens.getValue(device.text!!), language.text!!, fontScale = scale.number) {
                setAppContent(TestApp(this)) {
                    CustomCityDialog(LogicData.cities, allCountryZones, null, onSave = {}, onDismiss = {})
                }
                val insets = DeviceInsets(device.text!!)
                setDialogInsets(0.dp, insets.top.dp, insets.bottom.dp)
                for (step in steps.jsonArray) {
                    val (action, places) = step.jsonArray
                    does(action.text!!.removePrefix("~"), insets)
                    val case = "${device.text} ${language.text} x $scale after '${action.text}'"
                    if (places !is JsonObject) continue
                    if (case in unsettled) assertEquals("the menu $case", "menu" in places, isMenuOpen())
                    else CustomCityPlaces(this, language.text!!).compare(case, places)
                }
            }
        }
        assertEquals("", differences.joinToString("\n"))
    }

    @Test
    fun `the dialog for an existing city is laid out as in the Flutter app`() {
        for (layout in reference.list("editing")) {
            val (device, language, scale, places) = layout.jsonArray
            uiTest(screens.getValue(device.text!!), language.text!!, fontScale = scale.number) {
                val city = custom(country = "Japan", flag = "jp.webp")
                setAppContent(TestApp(this)) {
                    CustomCityDialog(LogicData.cities, allCountryZones, city, onSave = {}, onDismiss = {})
                }
                val insets = DeviceInsets(device.text!!)
                setDialogInsets(0.dp, insets.top.dp, insets.bottom.dp)
                CustomCityPlaces(this, language.text!!, isEditing = true)
                    .compare("editing: ${device.text} ${language.text} x $scale", places.jsonObject)
            }
        }
        assertEquals("", differences.joinToString("\n"))
    }

    @Test
    fun `the dialog for a name is laid out as in the Flutter app`() {
        for (layout in reference.list("name")) {
            val (device, language, scale, places) = layout.jsonArray
            uiTest(screens.getValue(device.text!!), language.text!!, fontScale = scale.number) {
                val city = LogicData.city("Honolulu").withLabel("Mama")
                setAppContent(TestApp(this)) { RenameCityDialog(city, onSave = {}, onDismiss = {}) }
                val insets = DeviceInsets(device.text!!)
                setDialogInsets(insets.keyboard.dp, insets.top.dp, insets.bottom.dp)
                val case = "name: ${device.text} ${language.text} x $scale"
                compareNamePlaces(case, language.text!!, places.jsonObject)
            }
        }
        assertEquals("", differences.joinToString("\n"))
    }

    private inner class DeviceInsets(device: String) {
        private val values = reference.map("devices").getValue(device).jsonArray.map { it.number }
        val top = values[2]
        val bottom = values[3]
        val keyboard = values[4]
    }

    private fun PageTest.does(step: String, insets: DeviceInsets) {
        when (step.substringBefore(' ')) {
            "" -> Unit
            "keyboard" -> openKeyboard(insets)
            "name" -> {
                tap(reach(field(DialogField.Name)))
                type(DialogField.Name, step.substringAfter(' '))
            }
            "type" -> {
                val (field, text) = step.substringAfter(' ').split(' ', limit = 2)
                type(dialogField(field), text)
            }
            "tap" -> tap(reach(field(dialogField(step.substringAfter(' ')))))
            "pick" -> pick(step.substringAfter(' '))
            "enter" -> {
                onNode(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).performImeAction()
                waitForIdle()
            }
            else -> error("unknown step $step")
        }
    }

    /** Slides it in like the system does, from frame to frame. */
    private fun PageTest.openKeyboard(insets: DeviceInsets) {
        mainClock.autoAdvance = false
        for (frame in 1..20) {
            setDialogInsets((insets.keyboard * frame / 20).dp, insets.top.dp, insets.bottom.dp)
            mainClock.advanceTimeByFrame()
        }
        mainClock.autoAdvance = true
        waitForIdle()
    }

    /** Scrolls to it if it is out of sight, up to the top like the tests of Flutter. */
    private fun PageTest.reach(node: SemanticsNodeInteraction): SemanticsNodeInteraction {
        val space = dialogContent().getUnclippedBoundsInRoot()
        val bounds = node.getUnclippedBoundsInRoot()
        val middle = (bounds.top + bounds.bottom) / 2
        if (middle < space.top || middle > space.bottom) scrollDialog(bounds.top - space.top)
        return node
    }

    private fun PageTest.compareNamePlaces(case: String, language: String, places: JsonObject) {
        val texts = resourcesIn(language)
        val cityName = LogicData.placeNames(language).cityName(LogicData.city("Honolulu"))
        fun text(id: Int, vararg values: Any) =
            onNodeWithText(texts.getString(id, *values), useUnmergedTree = true)
        val pixel = 1 / density.density
        fun check(
            part: String,
            node: SemanticsNodeInteraction,
            edges: String,
            inset: Float = 0f,
            pixels: Int = 3,
            bounds: DpRect = node.getUnclippedBoundsInRoot(),
        ) = check("$case: $part", bounds, places.getValue(part), edges, inset, pixels * pixel)
        check("title", text(R.string.own_name), "ltb")
        check("field", field(DialogField.Name), "ltrb")
        val (_, top, _, bottom) = places.getValue("label 1").jsonArray.map { it.number }
        // In landscape the keyboard leaves no room for it.
        val help = text(R.string.own_name_help, cityName)
        if (bottom > top) check("label 1", help, "ltb", bounds = help.getBoundsInRoot())
        check("cancel", onNodeWithText(texts.getString(R.string.cancel)), "ltrb", inset = 4f, pixels = 5)
        check("confirm", onNodeWithText(texts.getString(R.string.ok)), "ltrb", inset = 4f)
        // The hint is where the text was.
        type(DialogField.Name, "")
        check("label", onNodeWithText(cityName, useUnmergedTree = true), "lt")
    }

    private inner class CustomCityPlaces(
        private val test: PageTest,
        language: String,
        isEditing: Boolean = false,
    ) {
        private val texts = resourcesIn(language)
        private val title = if (isEditing) R.string.edit_custom_city else R.string.add_custom_city
        private val save = if (isEditing) R.string.save else R.string.add

        private fun text(id: Int) = test.onNodeWithText(texts.getString(id), useUnmergedTree = true)

        fun compare(case: String, places: JsonObject) {
            val pixel = 1 / test.density.density
            fun check(
                part: String,
                node: SemanticsNodeInteraction,
                edges: String,
                inset: Float = 0f,
                pixels: Int = 3,
            ) {
                val bounds = node.getUnclippedBoundsInRoot()
                check("$case: $part", bounds, places.getValue(part), edges, inset, pixels * pixel)
            }
            check("title", text(title), "ltb")
            check("field", test.field(DialogField.Name), "ltrb")
            check("field 1", test.field(DialogField.Country), "ltrb")
            check("field 2", test.field(DialogField.TimeZone), "ltrb")
            check("label", text(R.string.city_name), "lt")
            check("label 1", text(R.string.country), "lt")
            check("label 2", text(R.string.iana_time_zone), "lt")
            val cancel = test.onNodeWithText(texts.getString(R.string.cancel))
            check("cancel", cancel, "ltrb", inset = 4f, pixels = 5)
            check("confirm", test.onNodeWithText(texts.getString(save)), "ltrb", inset = 4f)
            check("content", test.dialogContent(), "ltrb")

            val isOpen = test.isMenuOpen()
            if (isOpen != "menu" in places) differences += "$case: the menu is open: $isOpen"
            if (!isOpen || "menu" !in places) return
            check("menu", test.menu(), "ltrb", inset = 8f, pixels = 5)
            val entries = test.onAllNodes(isEntry)
            val labels = test.onAllNodes(
                hasAnyAncestor(hasScrollToIndexAction()) and hasText("", substring = true),
                useUnmergedTree = true,
            )
            for ((index, name) in listOf("", " 1", " 2").withIndex()) {
                if ("entry$name" in places) check("entry$name", entries[index], "ltrb", pixels = 5)
                if ("entry label$name" in places) check("entry label$name", labels[index], "ltb")
            }
        }
    }

    private fun PageTest.isMenuOpen() =
        onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().isNotEmpty()

    /**
     * Notes if the [edges] of [bounds] are elsewhere. The reference is [inset] higher: a button there has
     * the space for fingers, and a menu the space around its entries.
     *
     * Compose rounds the place of everything and makes the box of a text up to two pixels wider than its
     * letters, which adds up for the button beside another and for a menu as wide as its widest entry.
     */
    private fun check(
        case: String,
        bounds: DpRect,
        expected: JsonElement,
        edges: String,
        inset: Float,
        tolerance: Float,
    ) {
        val actual = listOf(bounds.left, bounds.top, bounds.right, bounds.bottom).map { it.value }
        val (left, top, right, bottom) = expected.jsonArray.map { it.number }
        val wanted = listOf(left, top + inset, right, bottom - inset)
        val isWrong = "ltrb".indices.any { "ltrb"[it] in edges && abs(actual[it] - wanted[it]) > tolerance }
        if (isWrong) differences += "$case is at $actual instead of $wanted"
    }
}

/** The field with this name in the scripts of the Dart code. */
internal fun dialogField(name: String): DialogField = when (name) {
    "name" -> DialogField.Name
    "country" -> DialogField.Country
    "zone" -> DialogField.TimeZone
    else -> error("no field $name")
}
