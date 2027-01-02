package io.github.muhrafitriandi.inspectra.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JsonRowsTest {
    private fun rows(json: String, vararg toggled: String) = treeRows(Json.parseToJsonElement(json), toggled.toSet())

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
            listOf("0 a 2 items Group", "1 0 1.50 Number", "1 1 \"x\" Text", "0 b 1 field Group", "1 c true Word", "0 d empty list Word", "0 e null Word"),
            rows("""{"a":[1.50,"x"],"b":{"c":true},"d":[],"e":null}""").map { "${it.depth} ${it.name} ${it.value} ${it.kind}" },
        )
    }

    @Test
    fun a_closed_group_hides_what_is_in_it() {
        val json = """{"a":{"b":{"c":1}},"d":2}"""
        assertEquals(listOf("/a", "/d"), rows(json, "/a").map { it.path })
        assertEquals(listOf("/a", "/a/b", "/d"), rows(json).map { it.path })
        assertEquals(listOf("/a", "/a/b", "/a/b/c", "/d"), rows(json, "/a/b").map { it.path })
    }

    @Test
    fun only_the_first_of_a_list_starts_open_and_the_others_tell_what_is_in_them() {
        val json = """{"items":[{"id":1,"more":[1]},{"id":2,"size":"L","tags":[1,2],"note":"less ice"},[1,2]]}"""
        assertEquals(listOf("/items", "/items/0", "/items/0/id", "/items/0/more", "/items/1", "/items/2"), rows(json).map { it.path })
        assertEquals(listOf("", "", "", "1", "id: 2, size: L, tags: 2 items", "1, 2"), rows(json).map { it.peek })
        assertTrue(treeRows(Json.parseToJsonElement(json), isAllOpen = true).all { it.kind != JsonKind.Group || it.isOpen })
    }

    @Test
    fun paths_are_unique_whatever_the_names() {
        val paths = treeRows(Json.parseToJsonElement("""{"a/b":{"c":1},"a":{"b/c":1,"b":{"c":1}},"a~1b":1}"""), isAllOpen = true).map { it.path }
        assertEquals(paths.distinct(), paths)
    }

    @Test
    fun the_same_name_twice_becomes_a_list() {
        val json = pairsAsJson(listOf("a" to "1", "b" to "2", "a" to "3"))
        assertEquals("""{"a":["1","3"],"b":"2"}""", json.toString())
        assertEquals(JsonKind.Text, JsonPrimitive("1").kind)
    }
}
