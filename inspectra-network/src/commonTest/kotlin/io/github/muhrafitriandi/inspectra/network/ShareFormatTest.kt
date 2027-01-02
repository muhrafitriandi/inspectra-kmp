package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class ShareFormatTest {
    private val masking = Masking(Redaction.Default)
    private val json = listOf("Content-Type" to "application/json")
    private val order = call("POST", "https://api.a.b/v1/orders?dry=1", json, bodyOf("""{"item":7}"""), 422, json, bodyOf("""{"total":1.50}""")).copy(duration = 214.milliseconds)
    private val lost = call("GET", "https://cdn.a.b/x", status = null, outcome = Outcome.Failed("timeout"), id = 2).copy(startedAt = Instant.fromEpochSeconds(-5))

    @Test
    fun markdown_has_a_block_for_each_part() {
        val text = ShareFormat.Markdown.textOf(listOf(order), "x", setOf(CallPart.General, CallPart.ResponseBody))
        assertContains(text, "### POST /v1/orders: 422\n\n- POST https://api.a.b/v1/orders?dry=1\n- Status: 422")
        assertContains(text, "**Response body**\n\n```json\n{\n  \"total\": 1.50\n}\n```")
        assertFalse("Request body" in text)
    }

    @Test
    fun a_body_cannot_end_its_own_block() {
        val text = ShareFormat.Markdown.textOf(listOf(call(responseBody = bodyOf("a\n```\nb"))), "x", setOf(CallPart.ResponseBody))
        assertContains(text, "````\na\n```\nb\n````")
    }

    @Test
    fun text_separates_the_calls() {
        val text = ShareFormat.Text.textOf(listOf(order, lost), "x")
        assertContains(text, "Request body\n------------\n{\n  \"item\": 7\n}")
        assertContains(text, "\n\n${"=".repeat(40)}\n\nGET https://cdn.a.b/x")
    }

    @Test
    fun har_has_what_the_format_asks_for() {
        val entries = Json.parseToJsonElement(ShareFormat.Har.textOf(listOf(order, lost), "x")).jsonObject.getValue("log").jsonObject.getValue("entries").jsonArray
        assertEquals(
            listOf("https://cdn.a.b/x", "https://api.a.b/v1/orders?dry=1"),
            entries.map {
                it.jsonObject.getValue("request").jsonObject.getValue("url").jsonPrimitive.content
            },
            "oldest first",
        )
        val (failed, done) = entries.map { it.jsonObject }
        assertEquals("1969-12-31T23:59:55Z", failed.getValue("startedDateTime").jsonPrimitive.content)
        assertEquals("0", failed.getValue("response").jsonObject.getValue("status").jsonPrimitive.content)
        assertEquals(setOf("startedDateTime", "time", "request", "response", "cache", "timings"), done.keys)
        assertEquals(setOf("method", "url", "httpVersion", "cookies", "headers", "headersSize", "bodySize", "queryString", "postData"), done.getValue("request").jsonObject.keys)
        assertEquals("""{"size":14,"mimeType":"application/json","text":"{\"total\":1.50}"}""", done.getValue("response").jsonObject.getValue("content").toString())
    }

    /** Files of this version are out there for good. When this test fails, the version has to rise. */
    @Test
    fun a_collection_looks_as_documented() = assertEquals(
        """
        {
          "format": "inspectra-collection",
          "version": 1,
          "readableSince": 1,
          "name": "Sprint 10",
          "hosts": {
            "api": "https://api.a.b",
            "cdn": "https://cdn.a.b"
          },
          "calls": [
            {
              "method": "POST",
              "host": "api",
              "path": "/v1/orders",
              "query": "dry=1",
              "at": "1970-01-01T00:00:00Z",
              "request": {
                "headers": [
                  "Content-Type: application/json"
                ],
                "body": {
                  "item": 7
                }
              },
              "response": {
                "status": 422,
                "ms": 214,
                "headers": [
                  "Content-Type: application/json"
                ],
                "body": {
                  "total": 1.50
                }
              }
            },
            {
              "method": "GET",
              "host": "cdn",
              "path": "/x",
              "at": "1969-12-31T23:59:55Z",
              "request": {},
              "response": {
                "failure": "timeout"
              }
            }
          ]
        }

        """.trimIndent(),
        ShareFormat.Collection.textOf(listOf(order, lost), "Sprint 10"),
    )

    @Test
    fun a_collection_keeps_servers_apart() {
        val calls = listOf("https://api.a.b/", "http://api.a.b/", "http://10.0.2.2:8080/").map { call(url = it) }
        assertEquals(mapOf("https://api.a.b" to "api", "http://api.a.b" to "api2", "http://10.0.2.2:8080" to "host"), CollectionFile.hostsOf(calls))
    }

    @Test
    fun a_collection_keeps_bodies_that_are_no_json() {
        assertContains(CollectionFile.write("x", listOf(call(responseBody = bodyOf("a=1")))), """"bodyText": "a=1"""")
        assertContains(CollectionFile.write("x", listOf(call(responseBody = NetworkBody(null, 9, "image")))), """"bodyNote": "image"""")
    }

    @Test
    fun names_a_file_after_what_is_in_it() {
        assertEquals("post-v1-orders-422", order.label.slug())
        assertEquals("inspectra", "•••".slug())
        assertEquals("sprint-10.inspectra.json", ShareForm(listOf(order), "Sprint 10!", ShareFormat.Collection).output(masking).file.name)
    }

    @Test
    fun a_command_does_not_count_what_only_the_answer_has() {
        val call = order.copy(responseBody = bodyOf("""{"email":"a@b.c"}"""))
        assertEquals(emptyMap(), ShareForm(listOf(call), "x", ShareFormat.Curl).apply { choose(ShareFormat.Curl) }.output(masking).personal)
        val read = ShareForm(listOf(call), "x").output(masking)
        assertEquals(setOf(PersonalKind.Email), read.personal.keys)
        assertFalse("a@b.c" in read.file.text, "hidden unless someone shows it")
    }

    @Test
    fun a_report_says_what_happened_and_what_came_before() {
        val failed = order.copy(responseBody = bodyOf("""{"message":"Out of stock","email":"a@b.c"}"""))
        val text = reportText(failed, listOf(lost, call(id = 3)), " It is accepted ", listOf("App" to "Kopi 1.0", "Phone" to "Pixel 8"))
        assertContains(text, "## POST /v1/orders answered 422\n\n**What happened:** 422 Unprocessable")
        assertContains(text, ": Out of stock  \n**Expected:** It is accepted  \n**App:** Kopi 1.0  \n**Phone:** Pixel 8  \n**At:** ")
        assertContains(text, Regex("1\\. ..:..:.. GET /users: 200\n2\\. ..:..:.. GET /x: Failed"))
        assertFalse("?dry" in text)
        assertContains(reportText(lost, emptyList(), "", emptyList()), "**What happened:** Failed: timeout  \n**Expected:** (not filled in)")
    }
}
