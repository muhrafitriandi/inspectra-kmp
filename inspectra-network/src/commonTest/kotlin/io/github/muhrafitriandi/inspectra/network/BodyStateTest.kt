package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BodyStateTest {
    private val order =
        """{"id":12345678901234567890,"price":1.50,"phone":"0812","paid":true,"note":null,""" +
            """"items":[{"name":"Tea","qty":1},{"name":"Milk","qty":2}],"address":{"city":"Jakarta"}}"""

    private fun BodyState.compact() = text.lines().joinToString("") { it.trim() }.replace("\": ", "\":")

    private fun BodyState.edit(vararg path: String, change: FieldForm.() -> Unit) = apply(assertNotNull(edit(path.toList())).apply(change))

    private fun BodyState.add(vararg path: String, change: FieldForm.() -> Unit) = apply(newIn(path.toList()).apply(change))

    private fun BodyState.names() = rows.map { row ->
        "  ".repeat(maxOf(row.depth - 1, 0)) + when (row) {
            is EditRow.Value -> "${row.name}=${row.text}"
            is EditRow.Group -> "${row.name} (${row.size})"
            is EditRow.Add -> "+${row.path.lastOrNull().orEmpty()}"
        }
    }

    private fun BodyState.group(vararg path: String) = rows.filterIsInstance<EditRow.Group>().single { it.path == path.toList() }

    @Test
    fun shows_the_fields_in_their_order() {
        val body = BodyState(order)
        assertEquals(
            listOf(
                "id=12345678901234567890", "price=1.50", "phone=0812", "paid=true", "note=",
                "items (2 items)", "  1. Tea, 1 (2 fields)", "    name=Tea", "    qty=1", "  +0", "  2. Milk, 2 (2 fields)", "+items",
                "address (1 field)", "  city=Jakarta", "+address", "+",
            ),
            body.names(),
        )
        assertEquals(order, body.text, "looking changes nothing")
    }

    @Test
    fun a_change_leaves_everything_else_exactly_as_it_was() {
        val body = BodyState(order)
        body.set(listOf("items", "1", "qty"), assertNotNull(FieldType.Number.valueOf("3")))
        assertEquals(order.replace("\"qty\":2", "\"qty\":3"), body.compact())
    }

    @Test
    fun renaming_keeps_the_place_and_what_is_open() {
        val body = BodyState(order)
        body.toggle(body.group("items", "1"))
        assertEquals("items is now lines", body.edit("items") { name = " lines " }?.message)
        assertEquals(order.replace("items", "lines"), body.compact())
        assertTrue(body.group("lines", "1").isOpen)
    }

    @Test
    fun a_name_can_be_there_only_once() {
        val body = BodyState(order)
        val form = assertNotNull(body.edit(listOf("price"))).apply { name = "phone" }
        assertEquals("phone is there already. The app would read only one of them.", form.problem())
        assertNull(body.apply(form))
        assertFalse(body.newIn(emptyList()).apply { name = "id" }.canSave)
        assertTrue(body.newIn(listOf("address")).apply { name = "id" }.canSave, "another object")
        assertEquals(order, body.text)
    }

    @Test
    fun guesses_the_type_until_someone_chooses() {
        val form = BodyState("{}").newIn(emptyList())
        val guesses = listOf("25", "1.50", "0812", "", "true", "-3").map {
            form.type(it)
            form.type
        }
        assertEquals(listOf(FieldType.Number, FieldType.Number, FieldType.Text, FieldType.Text, FieldType.Text, FieldType.Number), guesses)
        form.choose(FieldType.Text)
        form.type("25")
        assertEquals(FieldType.Text, form.type)
    }

    @Test
    fun a_number_never_becomes_a_text_by_itself() {
        val body = BodyState(order)
        val form = assertNotNull(body.edit(listOf("price"))).apply { type("12a") }
        assertEquals("\"12a\" isn't a number. Choose Text to keep it.", form.problem())
        form.choose(FieldType.Text)
        body.apply(form)
        assertEquals(order.replace("1.50", "\"12a\""), body.compact())
    }

    @Test
    fun adds_fields_and_items() {
        val body = BodyState(order)
        body.add("address") {
            name = "zip"
            type("12950")
        }
        assertEquals("Item 3 is a copy of item 2", body.addLikeLast(listOf("items"))?.message)
        assertEquals(
            order.replace("\"Jakarta\"", "\"Jakarta\",\"zip\":12950").replace("\"qty\":2}", "\"qty\":2},{\"name\":\"Milk\",\"qty\":2}"),
            body.compact(),
        )
    }

    @Test
    fun a_new_item_is_of_the_same_kind() {
        fun added(list: String) = BodyState(list).run {
            val change = addLikeLast(emptyList())
            if (change == null) null else compact()
        }
        assertEquals("[\"a\",\"\"]", added("[\"a\"]"))
        assertEquals("[1,0]", added("[1]"))
        assertEquals("[true,false]", added("[true]"))
        assertEquals("[[1],[1]]", added("[[1]]"))
        assertNull(added("[]"), "then someone has to say what goes in")
    }

    @Test
    fun removes_fields_and_items() {
        val body = BodyState(order)
        assertEquals("note removed", body.remove(assertNotNull(body.edit(listOf("note"))))?.message)
        assertEquals("Item 1 removed", body.remove(assertNotNull(body.edit(listOf("items", "0"))))?.message)
        assertEquals(order.replace("\"note\":null,", "").replace("{\"name\":\"Tea\",\"qty\":1},", ""), body.compact())
    }

    @Test
    fun undo_never_throws_newer_typing_away() {
        val body = BodyState(order)
        val removed = assertNotNull(body.remove(assertNotNull(body.edit(listOf("id")))))
        assertTrue(body.undo(removed))
        assertEquals(order, body.text)
        val again = assertNotNull(body.remove(assertNotNull(body.edit(listOf("id")))))
        body.set(listOf("phone"), FieldType.Text.valueOf("1")!!)
        val newer = body.text
        assertFalse(body.undo(again))
        assertEquals(newer, body.text)
    }

    @Test
    fun saving_without_a_change_changes_nothing() {
        val body = BodyState(order)
        assertNull(body.edit("items") {})
        assertNull(body.edit("price") {})
        assertEquals(order, body.text)
    }

    @Test
    fun changing_the_type_warns_about_what_is_inside() {
        val form = assertNotNull(BodyState(order).edit(listOf("items")))
        assertNull(form.warning())
        form.choose(FieldType.Null)
        assertEquals("Its 2 items will be gone.", form.warning())
    }

    @Test
    fun text_with_a_mistake_stays_and_has_no_fields() {
        val body = BodyState("{\n \"a\": oops\n}")
        assertEquals("line 2: \"oops\" needs quotes", body.mistake.toString())
        assertEquals(emptyList(), body.rows)
        body.text = "{\"a\": \"fixed\"}"
        assertEquals(listOf("a=fixed", "+"), body.names())
    }

    @Test
    fun an_empty_body_can_become_an_object_or_a_list() {
        val body = BodyState(" ")
        assertNull(body.mistake)
        assertEquals(emptyList(), body.rows)
        val list = body.startList()
        assertEquals(listOf("+"), body.names())
        body.undo(list)
        body.add { name = "a" }
        assertEquals("{\"a\":\"\"}", body.compact())
    }

    @Test
    fun a_single_value_is_for_the_json_view() {
        val body = BodyState("5")
        assertTrue(body.isSingleValue)
        assertEquals(emptyList(), body.rows)
    }

    @Test
    fun odd_names_are_only_names() {
        val body = BodyState("""{"a.b":1,"":2,"0":3,"é \"x\"":4}""")
        body.set(listOf("a.b"), FieldType.Number.valueOf("9")!!)
        body.set(listOf("0"), FieldType.Number.valueOf("8")!!)
        assertEquals("""{"a.b":9,"":2,"0":8,"é \"x\"":4}""", body.compact())
    }
}
