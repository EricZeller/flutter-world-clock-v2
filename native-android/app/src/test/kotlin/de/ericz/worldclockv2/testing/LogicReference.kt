package de.ericz.worldclockv2.testing

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals

/** A file of the repository, seen from the folder that unit tests run in. */
fun repositoryFile(path: String) = File("../../$path")

/**
 * Results of the Dart code, written by the tests in `tools/reference`
 * to `src/test/resources/reference`.
 */
class LogicReference private constructor(private val file: String, val values: JsonObject) {
    operator fun get(key: String): JsonElement = values.getValue(key)

    fun list(key: String): JsonArray = get(key).jsonArray

    fun map(key: String): JsonObject = get(key).jsonObject

    /**
     * Compares the [lines] of each group with those of Dart, of which only the
     * hash and the number are stored under [key]. Other lines are written to a
     * file, to be compared with the ones of Dart.
     */
    fun assertLines(key: String, lines: Map<String, List<String>>) {
        val expected = map(key)
        assertEquals("the groups of $key", expected.keys.toList(), lines.keys.toList())
        val wrong = lines.filter { (group, actual) ->
            val (hash, count) = expected.getValue(group).jsonArray.map { it.jsonPrimitive.content }
            count != "${actual.size}" || hash != fnv1a(actual.joinToString("\n").toByteArray())
        }
        for ((group, actual) in wrong.entries.take(20)) {
            val name = group.replace(Regex("[^A-Za-z0-9+-]"), "_")
            val target = File("build/reference/kotlin/$file/$key/$name.txt")
            target.parentFile?.mkdirs()
            target.writeText(actual.joinToString("\n", postfix = "\n"))
        }
        if (wrong.isEmpty()) return
        val group = wrong.keys.first()
        throw AssertionError(
            """
            |${wrong.size} of ${lines.size} groups differ from Dart: ${wrong.keys.take(20)}
            |First lines of $group here: ${wrong.getValue(group).take(3)}
            |The lines are in app/build/reference/kotlin/$file/$key.
            |This writes those of Dart to app/build/reference/dart/$file/$key:
            |REFERENCE_LINES='$group' ${command(file)}
            """.trimMargin(),
        )
    }

    companion object {
        /** What writes the [file] anew: `logic_time` comes from `logic_reference_test.dart`. */
        private fun command(file: String) =
            "flutter test native-android/tools/reference/${file.substringBefore('_')}_reference_test.dart"

        fun load(file: String): LogicReference {
            val source = File("src/test/resources/reference/$file.json").readText()
            val values = Json.parseToJsonElement(source).jsonObject
            for ((path, hash) in values.getValue("inputs").jsonObject) {
                assertEquals(
                    "$path is not the one $file.json was made from; run: ${command(file)}",
                    hash.jsonPrimitive.content,
                    fnv1a(repositoryFile(path).readBytes()),
                )
            }
            return LogicReference(file, values)
        }

        /** The 64-bit FNV-1a hash that reference.dart calculates. */
        private fun fnv1a(bytes: ByteArray): String {
            var hash = -0x340d631b7bdddcdbL
            for (byte in bytes) hash = (hash xor (byte.toLong() and 0xff)) * 0x100000001b3L
            return java.lang.Long.toUnsignedString(hash, 16).padStart(16, '0')
        }
    }
}

/** The text of a JSON string or number, `null` for `null`. */
val JsonElement.text: String? get() = (this as? JsonPrimitive)?.contentOrNull

/** The texts of a JSON list. */
val JsonElement.texts: List<String> get() = jsonArray.map { it.jsonPrimitive.content }

/** A number of which Dart wrote the 64 bits. */
fun doubleOfBits(bits: String): Double =
    Double.fromBits(java.lang.Long.parseUnsignedLong(bits, 16))
