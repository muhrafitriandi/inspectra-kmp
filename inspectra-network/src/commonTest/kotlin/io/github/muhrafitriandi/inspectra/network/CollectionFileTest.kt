package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.PickedFile
import io.github.muhrafitriandi.inspectra.core.Redaction
import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.alphanumeric
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class CollectionFileTest {
    /** A file of version 1 as it was first shared. It has to open for good, so don't change it: add another one. */
    private val first = """
        {
          "format": "inspectra-collection",
          "version": 1,
          "readableSince": 1,
          "name": "Sprint 10",
          "note": "Checkout with a voucher",
          "labels": ["Checkout", "Release 4.12"],
          "hosts": { "api": "https://api.a.b" },
          "calls": [
            {
              "group": "Orders",
              "method": "POST",
              "host": "api",
              "path": "/v1/orders",
              "query": "dry=1",
              "at": "2027-01-02T10:00:00.123Z",
              "request": { "headers": ["Content-Type: application/json"], "body": { "item": 7 } },
              "response": { "status": 422, "ms": 214, "headers": ["X-Time: 10:30"], "body": { "total": 1.50 } }
            },
            { "method": "GET", "host": "api", "path": "/v1/menu", "request": {}, "response": { "failure": "timeout", "ms": 15000 } },
            { "method": "GET", "host": "api", "path": "/logo.png", "response": { "status": 200, "bodyNote": "image/png isn't text" }, "somethingNew": 1 }
          ],
          "mocks": [
            { "on": true, "method": "GET", "url": "/v1/menu", "delayMs": 300, "status": 500, "body": { "price": 18000.0 } },
            { "url": "/v1/pay", "bodyContains": "voucher", "failure": "timeout" }
          ]
        }
    """.trimIndent()

    private fun reads(text: String) = readFile(PickedFile("sprint.inspectra.json", text), Redaction.Default)

    private fun fails(text: String?) = assertFailsWith<UnreadableFile> { readFile(PickedFile("x.json", text), Redaction.Default) }.message

    @Test
    fun opens_the_first_version_for_good() {
        val file = reads(first)
        val collection = file.collection
        assertEquals(Triple("Sprint 10", "Checkout with a voucher", listOf("Checkout", "Release 4.12")), Triple(collection.name, collection.note, collection.labels))
        val (order, menu, logo) = collection.calls
        assertEquals("Orders", order.group)
        assertEquals(
            NetworkCall(
                1,
                "POST",
                "https://api.a.b/v1/orders?dry=1",
                Instant.parse("2027-01-02T10:00:00.123Z"),
                listOf("Content-Type" to "application/json"),
                NetworkBody("""{"item":7}""", 10, null),
                422,
                listOf("X-Time" to "10:30"),
                NetworkBody("""{"total":1.50}""", 14, null),
                Outcome.Done,
                214.milliseconds,
            ),
            order.call,
        )
        assertEquals(Outcome.Failed("timeout"), menu.call.outcome)
        assertFalse(menu.call.hasTime)
        assertEquals(NetworkBody(null, null, "image/png isn't text"), logo.call.responseBody)
        assertEquals(
            listOf(
                Mock(1, isOn = true, method = "GET", url = "/v1/menu", answer = MockAnswer(status = 500, body = "{\n  \"price\": 18000.0\n}", delayMillis = 300)),
                Mock(2, isOn = false, url = "/v1/pay", bodyContains = "voucher", answer = MockAnswer(MockFailure.Timeout)),
            ),
            file.mocks,
        )
    }

    @Test
    fun says_what_is_wrong_and_takes_nothing() {
        assertContains(fails(null), "larger than 20 MB")
        assertContains(fails("{\n  \"a\": \n}"), "no JSON")
        assertContains(fails("""{"a": 1}"""), "no collection")
        assertContains(fails("[1]"), "no collection")
        assertContains(fails(first.replace("\"readableSince\": 1", "\"readableSince\": 2")), "Update Inspectra")
        assertContains(fails(first.replace("\"path\": \"/logo.png\", ", "")), "Call 3 has no path")
        assertContains(fails(first.replace("\"host\": \"api\", \"path\": \"/logo.png\"", "\"host\": \"cdn\", \"path\": \"/logo.png\"")), "\"cdn\"")
        assertContains(fails(first.replace("\"status\": 500", "\"status\": 1000")), "Mock 1 has the status 1000")
        assertContains(fails(first.replace("X-Time: 10:30", "X-Time")), "Call 1 has a header")
        assertContains(fails("""{"format":"inspectra-collection","name":"x","calls":[]}"""), "no calls and no mocks")
    }

    @Test
    fun a_newer_file_that_this_version_understands_opens() = assertEquals(3, reads(first.replace("\"version\": 1", "\"version\": 7")).collection.calls.size)

    @Test
    fun masks_what_another_app_left_open() {
        val open = first.replace(
            "\"item\": 7",
            "\"password\": \"abc\"",
        ).replace("dry=1", "token=abc").replace("X-Time: 10:30", "Set-Cookie: a=abc").replace("18000.0", "1, \"pin\": 12")
        val file = reads(open)
        val order = file.collection.calls.first().call
        assertEquals("https://api.a.b/v1/orders?token=•••", order.url)
        assertEquals("•••", jsonOrNull(order.requestBody.text!!)?.children()?.single()?.second?.toString()?.trim('"'))
        assertEquals(listOf("Set-Cookie" to "•••"), order.responseHeaders)
        assertContains(file.mocks.first().answer.body, "\"pin\": \"•••\"")
        assertEquals(4, file.hidden)
    }

    @Test
    fun what_was_written_reads_the_same() = runTest {
        // Everything that JSON or a header line could trip over.
        val text = Arb.string(0..12, Codepoint.alphanumeric()).let { plain -> arbitrary { plain.bind() + listOf("", "é", " \"q\" ", "a: b", "\\", "👍", "{}").random(it.random) } }
        val header = arbitrary { "X-${Arb.string(1..5, Codepoint.alphanumeric()).bind()}" to text.bind().trim() }
        val json = Arb.element("""{"a":1.50}""", """{"n":12345678901234567890.10}""", "[]", """{"a":{"b":[null,true,"x\ny"]}}""", "0")
        val body = arbitrary {
            when (Arb.int(0..3).bind()) {
                0 -> NetworkBody(null, 0, null)
                1 -> NetworkBody(null, null, "Too large to keep")
                2 -> bodyOf(json.bind())
                else -> bodyOf("text " + text.bind())
            }
        }
        val calls = arbitrary {
            val status = Arb.int(200..599).orNull(.2).bind()
            val outcome = if (status == null) Outcome.Failed("lost: ${text.bind()}") else Outcome.Done
            NetworkCall(
                0,
                Arb.element("GET", "POST", "REPORT").bind(),
                "https://${Arb.element(
                    "api.a.b",
                    "10.0.0.2:8080",
                    "api.c.d",
                ).bind()}/v1/${Arb.string(0..5, Codepoint.alphanumeric()).bind()}${Arb.element("", "?a=1&b=%20").bind()}",
                Instant.fromEpochMilliseconds(Arb.long(1L..4_000_000_000_000L).bind()),
                Arb.list(header, 0..3).bind().byName(),
                body.bind(),
                status,
                if (status == null) emptyList() else Arb.list(header, 0..3).bind().byName(),
                if (status == null) null else body.bind(),
                outcome,
                Arb.int(0..90_000).orNull().bind()?.milliseconds,
            )
        }
        val saved = arbitrary { SavedCall(calls.bind(), text.bind(), calls.orNull().bind(), Arb.boolean().bind()) }
        checkAll(200, Arb.list(saved, 0..5), text, Arb.list(text, 0..3), Arb.boolean()) { list, note, labels, isCollecting ->
            val numbered = list.mapIndexed { index, it -> it.copy(call = it.call.copy(id = index + 1L), original = it.original?.copy(id = index + 1L)) }
            val collection = CallCollection(0, "x$note", note, labels, isCollecting, "file $note", numbered)
            assertEquals(collection, CollectionFile.read(CollectionFile.write(collection, isStored = true)).collection)
        }
    }

    @Test
    fun what_someone_changed_back_then_stays_on_the_phone() {
        val secret = call(responseBody = bodyOf("""{"old":1}"""))
        val text = CollectionFile.write(CallCollection(1, "x", isCollecting = true, source = "y", calls = listOf(SavedCall(call(), original = secret))))
        listOf("old", "original", "isCollecting", "source").forEach { assertFalse(it in text, it) }
    }

    @Test
    fun a_har_file_comes_in_masked() {
        val har = """
            {"log":{"entries":[
              {"startedDateTime":"2027-01-02T10:00:00.000+07:00","time":12.7,
               "request":{"method":"POST","url":"https://a.b/login?token=x","headers":[{"name":":path","value":"/login"},{"name":"Authorization","value":"Bearer x"}],"postData":{"text":"{\"password\":\"x\"}"}},
               "response":{"status":200,"headers":[{"name":"Content-Type","value":"application/json"},{"name":"Content-Encoding","value":"br"}],"content":{"encoding":"base64","text":"eyJhIjoxLjUwfQ=="}}},
              {"request":{"method":"GET","url":"https://a.b/lost","headers":[]},"response":{"status":0}},
              {"request":{"method":"GET","url":"data:image/png;base64,AA","headers":[]},"response":{"status":200}}
            ]}}
        """.trimIndent()
        val file = readFile(PickedFile("proxy.har", har), Redaction.Default)
        assertEquals("proxy", file.collection.name)
        val (login, lost) = file.collection.calls.map { it.call }
        assertEquals("https://a.b/login?token=•••", login.url)
        assertEquals(listOf("Authorization" to "•••"), login.requestHeaders)
        assertEquals("""{"password":"•••"}""", login.requestBody.text)
        assertEquals("""{"a":1.50}""", login.responseBody?.text)
        assertEquals(Instant.parse("2027-01-02T03:00:00Z"), login.startedAt)
        assertEquals(Outcome.Failed("No answer"), lost.outcome)
        assertEquals(2, file.collection.calls.size)
        assertEquals(3, file.hidden)
        assertContains(fails("""{"log":{"entries":[]}}"""), "no calls")
    }

    @Test
    fun our_own_har_file_opens() {
        val calls = listOf(call("POST", "https://a.b/x?y=1", body = bodyOf("""{"a":1}"""), responseBody = bodyOf("""{"b":2.0}""")))
        val read = readFile(PickedFile("x.har", ShareFormat.Har.textOf(calls, "x")), Redaction.Default).collection.calls.single().call
        assertEquals(calls.single().run { listOf(method, url, requestBody, responseBody, status) }, read.run { listOf(method, url, requestBody, responseBody, status) })
    }
}
