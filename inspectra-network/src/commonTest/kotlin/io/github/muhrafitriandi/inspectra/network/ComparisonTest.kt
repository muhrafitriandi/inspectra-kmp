package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

class ComparisonTest {
    private fun sent(body: String) = call("POST", "https://a.b/orders", body = bodyOf(body))

    private fun bodies(before: String, after: String) = Comparison(sent(before), sent(after))

    private fun Comparison.text() = differences.map { "${it.kind.sign} ${it.name}: ${it.before.inShort()} → ${it.after.inShort()}" }

    @Test
    fun finds_what_was_added_removed_and_changed() {
        val comparison = bodies("""{"a":1,"b":{"c":"x","d":null},"e":[1,2]}""", """{"b":{"c":"y","d":null,"f":null},"a":1,"e":[2,1]}""")
        assertEquals(listOf("~ b › c: \"x\" → \"y\"", "+ b › f: nothing → null", "~ e: [1, 2] → [2, 1]"), comparison.text(), "the order of fields says nothing")
        assertEquals(emptyList(), bodies("""{"a":1}""", """{ "a": 1 }""").differences)
    }

    @Test
    fun finds_items_by_a_key_of_their_own() {
        val before = """{"items":[{"item_id":1,"price":18000},{"item_id":2,"price":5}]}"""
        val new = """{"items":[{"item_id":3,"price":1},{"item_id":1,"price":19500},{"item_id":2,"price":5}]}"""
        val comparison = bodies(before, new)
        assertEquals(listOf("~ items › item_id 1 › price: 18000 → 19500", "+ items › item_id 3: nothing → { \"item_id\": 3, \"price\": 1 }"), comparison.text())
        val price = comparison.differences.first()
        assertEquals(Triple("items[].price", "items[0].price", "items[1].price"), Triple(price.pattern, price.paths.first, price.paths.second))
        assertEquals("+1500", price.note)

        val moved = bodies("""[{"id":"a"},{"id":"b"}]""", """[{"id":"b"},{"id":"a"}]""").differences.single()
        assertEquals(true to "The same items in another order", moved.isOrder to moved.note)
    }

    @Test
    fun without_a_key_the_place_decides() {
        // The same id twice is no key.
        assertEquals(
            listOf("~ 2. › n: 2 → 3", "+ 3.: nothing → { \"id\": 1 }"),
            bodies("""[{"id":1,"n":1},{"id":1,"n":2}]""", """[{"id":1,"n":1},{"id":1,"n":3},{"id":1}]""").text(),
        )
        assertEquals(listOf("~ 1.: { \"id\": null } → 5"), bodies("""[{"id":null}]""", """[5]""").text())
    }

    @Test
    fun says_when_a_value_became_something_else() {
        fun note(before: String, after: String) = bodies("""{"a":$before}""", """{"a":$after}""").differences.single().note
        assertEquals("Was text, now number", note("\"1\"", "1"))
        assertNull(note("\"1\"", "null"))
        assertEquals("−0.05", note("1.10", "1.05"))
        assertEquals("+1.5", note("1", "2.5"))
        assertNull(note("1.50", "1.5"), "the same number, written differently")
        assertNull(note("\"a\"", "\"b\""))
    }

    @Test
    fun keeps_apart_what_changes_with_every_call() {
        val before = call(
            headers = listOf("X-Request-ID" to "1", "Accept-Language" to "id"),
            responseHeaders = listOf("Date" to "a", "ETag" to "1", "Set-Cookie" to "a", "Set-Cookie" to "b"),
            responseBody = bodyOf("""{"meta":{"requestId":"1","server_time":1},"total":1}"""),
        )
        val after = call(
            headers = listOf("x-request-id" to "2", "accept-language" to "en"),
            responseHeaders = listOf("date" to "b", "etag" to "2", "Set-Cookie" to "a"),
            responseBody = bodyOf("""{"meta":{"requestId":"2","server_time":2},"total":2}"""),
        )
        val comparison = Comparison(before, after)
        assertEquals(listOf("Accept-Language", "ETag", "total"), comparison.differences.map { it.name })
        assertEquals(listOf("X-Request-ID", "Date", "Set-Cookie", "meta › requestId", "meta › server_time"), comparison.everyTime.map { it.name })
        assertFalse(comparison.linesOf(CallPart.ResponseHeaders)!!.any { "date" in it.text.lowercase() })

        val total = comparison.differences.last()
        val without = Comparison(before, after, setOf(comparison.keyOf(total)))
        assertTrue(total in without.everyTime && without.isLeftOut(total))
        assertFalse(without.isLeftOut(without.everyTime.first()))
        val elsewhere = Comparison(before.copy(url = "https://a.b/x"), after.copy(url = "https://a.b/x"), setOf(comparison.keyOf(total)))
        assertEquals(3, elsewhere.differences.size, "only for this endpoint")
    }

    @Test
    fun finds_what_the_error_is_about() {
        fun named(error: String, isFirst: Boolean = true): List<String> {
            val failed = sent("""{"items":[{"id":1,"n":1},{"id":2,"n":1}],"voucher":"X","note":"a"}""").copy(status = 422, responseBody = bodyOf(error))
            val worked = sent("""{"items":[{"id":1,"n":1},{"id":2,"n":2}],"voucher":null,"note":"b"}""")
            return (if (isFirst) Comparison(failed, worked) else Comparison(worked, failed)).namedInError.map { it.name }
        }
        assertEquals(listOf("voucher"), named("""{"details":[{"field":"voucher","issue":"has expired"}]}"""))
        assertEquals(listOf("voucher"), named("""{"errors":{"voucher":["has expired"]}}"""))
        listOf("items[1].n", "items.1.n", "/items/1/n").forEach { assertEquals(listOf("items › id 2 › n"), named("""{"field":"$it"}""", isFirst = false), it) }
        assertEquals(emptyList(), named("""{"message":"The voucher has expired","field":"items[0].n"}"""))
    }

    @Test
    fun says_what_it_means() {
        val failed = sent("""{"voucher":"X"}""").copy(status = 422, responseBody = bodyOf("""{"field":"voucher"}"""))
        val worked = sent("""{"voucher":"Y"}""")
        assertEquals("422 became 200" to "The app sent 1 thing differently. The error names voucher, and that changed.", Comparison(failed, worked).verdict)
        assertEquals("The app sent 1 thing differently. Start there.", Comparison(failed.copy(responseBody = null), worked).verdict.second)
        assertEquals("The app sent the same. So the reason is on the server, or in a hidden value.", Comparison(failed, failed.copy(status = 200)).verdict.second)
        assertEquals("No difference that matters" to "Everything is the same.", Comparison(worked, worked).verdict)
        val answers = Comparison(call(responseBody = bodyOf("""{"a":1}""")), call(responseBody = bodyOf("""{"a":2}""")))
        assertEquals("1 difference, same status" to "The app sent the same, and got another answer.", answers.verdict)
        val lost = call(status = null, outcome = Outcome.Failed("timeout"))
        assertEquals("Failed became 200", Comparison(lost, call()).verdict.first)
    }

    @Test
    fun says_how_time_and_size_changed() {
        val before = call(responseBody = NetworkBody(null, 2048, null)).copy(duration = 200.milliseconds)
        val after = call(responseBody = NetworkBody(null, 100, null)).copy(duration = 1_500.milliseconds)
        assertEquals("200 ms → 1.5 s, 1.3 s slower" to "2.0 KB → 100 B, 1.9 KB less", Comparison(before, after).run { took to received })
        assertEquals("200 ms, the same" to "2.0 KB → unknown", Comparison(before, before.copy(responseBody = null)).run { took to received })
    }

    @Test
    fun tells_what_it_cannot_tell() {
        val masked = sent("""{"pin":"•••","list":[{"id":1,"token":"•••"}],"n":1}""").copy(responseBody = NetworkBody(null, 9_000_000, "Too large to keep"))
        val comparison = Comparison(masked, masked)
        assertEquals(listOf("pin", "list › id 1 › token"), comparison.hidden)
        assertEquals(listOf("~ pin: \"•••\" → null"), bodies("""{"pin":"•••"}""", """{"pin":null}""").text())
    }

    @Test
    fun compares_forms_texts_and_missing_bodies() {
        assertEquals(listOf("~ b: \"x y\" → \"z\""), bodies("a=1&b=x%20y", "a=1&b=z").text())
        assertEquals(listOf("~ The whole request body: \"hello you\" → \"hello\""), bodies("hello you", "hello").text())
        assertEquals(DifferenceKind.Removed, Comparison(sent("""{"a":1}"""), sent("""{"a":1}""").copy(requestBody = NetworkBody(null, 0, null))).differences.single().kind)
        val other = Comparison(call("GET", "https://a.b/menu/1?x=1"), call("PUT", "https://dev.a.b/menu/2?x=1&y=2"))
        assertEquals(listOf("Method", "Server", "Path", "y"), other.differences.map { it.name })
    }

    @Test
    fun shows_lines_like_git() {
        fun lines(before: String, after: String) = diffLines(before.toList().map { "$it" }, after.toList().map { "$it" })?.joinToString("") { (it.kind?.sign ?: " ") + it.text }
        assertEquals(" a−b+x c", lines("abc", "axc"))
        assertEquals("+a b", lines("b", "ab"))
        assertEquals("−a−b", lines("ab", ""))
        assertEquals(" a a+a", lines("aa", "aaa"))
        assertEquals(1, diffLines(List(50_000) { "x" }, List(50_000) { "x" } + "y")?.count { it.kind != null }, "equal lines at the ends cost nothing")
        assertNull(diffLines(List(3_000) { "a$it" }, List(3_000) { "b$it" }))
    }

    @Test
    fun lines_lead_from_the_one_to_the_other() = runTest {
        val some = Arb.list(Arb.element("a", "b", "c"), 0..12)
        checkAll(some, some) { before, after ->
            val lines = diffLines(before, after)!!
            assertEquals(before, lines.filter { it.kind != DifferenceKind.Added }.map { it.text })
            assertEquals(after, lines.filter { it.kind != DifferenceKind.Removed }.map { it.text })
        }
    }

    @Test
    fun the_shared_text_gives_nobody_away() {
        val before = sent("""{"email":"ana@b.c","apiPin":"1","n":1,"to":[{"id":1,"phone":"0812"}]}""").copy(status = 422)
        val after = sent("""{"email":"budi@b.c","apiPin":"2","n":2,"to":[{"id":1,"phone":"0813"}]}""")
        val text = comparisonText(before, after, emptySet(), Masking(Redaction.Default.withNames("apiPin")))
        listOf("ana@", "budi@", "0812", "0813", "\"1\"").forEach { assertFalse(it in text, "$it in $text") }
        assertContains(text, "## POST /orders: 422 became 200")
        assertContains(text, "- Changed **email**: `\"•••\"` → `\"•••\"`")
        assertContains(text, "- Changed **n**: `1` → `2`")
        assertContains(text, "Hidden in both, so it may have changed: apiPin.")
    }

    @Test
    fun suggests_what_to_compare_with() {
        fun made(
            id: Long,
            status: Int,
            path: String = "/orders/$id",
        ) = call(url = "https://a.b$path", status = status, id = id).let { it.copy(startedAt = it.startedAt + id.minutes) }
        val running = call(status = null, outcome = Outcome.InProgress, id = 9)
        val recorded = listOf(made(6, 200, "/menu"), made(5, 500), made(4, 422), made(3, 200), made(2, 200), made(1, 404), running)
        val saved = made(8, 200)
        val collections = listOf(CallCollection(1, "Sprint", calls = listOf(SavedCall(saved), SavedCall(recorded[3].copy(id = 1)), SavedCall(made(7, 200, "/x")))))
        fun partners(id: Long) = Partners(recorded.first { it.id == id }, recorded, collections)
        val failed = partners(4)
        assertEquals(listOf(3L, 3L), listOf(failed.worked?.id, failed.best?.id))
        assertEquals(listOf(5L, 2L, 1L), failed.same.map { it.id })
        assertEquals(listOf(saved to "Sprint"), failed.saved, "without the copy of a recorded one")
        assertEquals(listOf(6L), failed.rest.map { it.id })
        assertEquals(listOf(2L, 3L, null), listOf(partners(3).best?.id, partners(1).best?.id, partners(6).best?.id))
        assertEquals(saved, Partners(recorded[3].copy(url = "https://a.b/orders/77"), emptyList(), collections).best)
    }
}
