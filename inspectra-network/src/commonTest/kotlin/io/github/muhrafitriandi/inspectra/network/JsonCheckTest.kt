package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class JsonCheckTest {
    private val quote = "\\" + "u00e9"

    @Test
    fun takes_what_is_json() {
        val right =
            listOf("""{"a":[1,-0.5,1.50,1e9,2E-3],"b":{"c":null},"d":true,"":""}""", "[]", " {} ", "5", "\"x\"", """["\n\"\\\/$quote"]""", "[{\"a\":1},{\"a\":2}]", "\"é😀\"")
        right.forEach {
            assertNull(jsonMistake(it), it)
            Json.parseToJsonElement(it)
        }
    }

    @Test
    fun says_where_the_mistake_is() {
        val mistakes = mapOf(
            "{\n  \"a\": 1\n  \"b\": 2\n}" to "line 3: a comma or } is missing",
            "{\n  \"a\": oops\n}" to "line 2: \"oops\" needs quotes",
            "{\n  \"a\": \"oops\n}" to "line 2: the closing quote is missing",
            "{\"a\" 1}" to "line 1: a colon is missing after \"a\"",
            "{a: 1}" to "line 1: a name in quotes is missing",
            "{\"a\": 1,}" to "line 1: a name in quotes is missing",
            "[1,]" to "line 1: a value is missing",
            "[1" to "line 1: a comma or ] is missing",
            "[" to "line 1: a value is missing",
            "{}\n{}" to "line 2: something follows after the end",
            "[01]" to "line 1: \"01\" needs quotes",
            "[.5]" to "line 1: \".5\" needs quotes",
            "[+5]" to "line 1: \"+5\" needs quotes",
            "[True]" to "line 1: \"True\" needs quotes",
            "['a']" to "line 1: \"'a'\" needs quotes",
            "[\"\\x\"]" to "line 1: a \\ that means nothing here",
            "[\"\\u12\"]" to "line 1: four digits are missing after \\u",
            "[\"\t\"]" to "line 1: a tab or another control character in a text",
            "<html>" to "line 1: \"<html>\" needs quotes",
        )
        mistakes.forEach { (text, mistake) -> assertEquals(mistake, jsonMistake(text)?.toString(), text) }
    }

    @Test
    fun two_fields_with_one_name_are_a_mistake() {
        val sameLetter = "\\" + "u0061"
        assertEquals("line 2: \"a\" is there twice", jsonMistake("{\"a\": 1,\n\"a\": 2}")?.toString())
        assertNotNull(jsonMistake("{\"a\": 1, \"$sameLetter\": 2}"))
        assertNull(jsonMistake("[{\"a\": 1}, {\"a\": {\"a\": 2}}]"))
    }

    /** Why this check exists: the library takes these, and would change them without a word. */
    @Test
    fun the_library_is_not_strict_enough() {
        assertEquals("oops", (Json.parseToJsonElement("[oops]") as List<*>).single().toString())
        assertNotNull(jsonMistake("[oops]"))
    }

    @Test
    fun a_body_that_is_too_deep_cannot_bring_the_app_down() {
        assertNull(jsonMistake("[".repeat(150) + "]".repeat(150)))
        assertEquals("line 1: more than 200 levels deep", jsonMistake("[".repeat(100_000))?.toString())
    }

    @Test
    fun what_the_library_refuses_is_refused_here_too() {
        listOf("{", "[1 2]", "{\"a\":}", "{\"a\":1]", "").forEach {
            assertFailsWith<Exception>(it) { Json.parseToJsonElement(it) }
            assertNotNull(jsonMistake(it), it)
        }
    }
}
