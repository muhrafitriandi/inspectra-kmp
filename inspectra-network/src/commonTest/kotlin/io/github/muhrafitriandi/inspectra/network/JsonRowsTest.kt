package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JsonRowsTest {
    private fun rows(json: String, vararg closed: String) = treeRows(Json.parseToJsonElement(json), closed.toSet())

    @Test
    fun json_is_spread_out_and_numbers_stay_as_they_are() {
        val json = """{"a":[1.50,12345678901234567890.123],"b\"":{},"c":[],"d":{"e":null}}"""
        val pretty = prettyJson(json)
        assertEquals(
            """
            {
              "a": [
                1.50,
                12345678901234567890.123
              ],
              "b\"": {},
              "c": [],
              "d": {
                "e": null
              }
            }
            """.trimIndent(),
            pretty,
        )
        assertEquals(json, Json.parseToJsonElement(pretty!!).toString())
    }

    @Test
    fun only_objects_and_lists_count_as_json() {
        listOf("a=1", "", "5", "\"text\"", "{\"a\":").forEach { assertNull(prettyJson(it), it) }
    }

    @Test
    fun a_tree_has_a_row_for_every_value() {
        assertEquals(
            listOf("0 a 2 items Group", "1 0 1.50 Number", "1 1 \"x\" Text", "0 b 1 field Group", "1 c true Word", "0 d no items Group", "0 e null Word"),
            rows("""{"a":[1.50,"x"],"b":{"c":true},"d":[],"e":null}""").map { "${it.depth} ${it.name} ${it.value} ${it.kind}" },
        )
    }

    @Test
    fun a_closed_group_hides_what_is_in_it() {
        val json = """{"a":{"b":{"c":1}},"d":2}"""
        assertEquals(listOf("/a", "/d"), rows(json, "/a").map { it.path })
        assertEquals(listOf("/a", "/a/b", "/d"), rows(json, "/a/b").map { it.path })
    }

    @Test
    fun paths_are_unique_whatever_the_names() {
        val paths = rows("""{"a/b":{"c":1},"a":{"b/c":1,"b":{"c":1}},"a~1b":1}""").map { it.path }
        assertEquals(paths.distinct(), paths)
    }

    @Test
    fun the_same_name_twice_becomes_a_list() {
        val json = pairsAsJson(listOf("a" to "1", "b" to "2", "a" to "3"))
        assertEquals("""{"a":["1","3"],"b":"2"}""", json.toString())
        assertEquals(JsonKind.Text, JsonPrimitive("1").kind)
    }
}
