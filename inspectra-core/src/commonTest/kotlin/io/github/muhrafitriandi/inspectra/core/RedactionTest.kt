package io.github.muhrafitriandi.inspectra.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RedactionTest {
    private val redaction = Redaction.Default

    @Test
    fun masks_the_usual_names_in_any_spelling() {
        listOf(
            "Authorization", "proxy-authorization", "Cookie", "Set-Cookie", "X-Api-Key", "apikey", "password", "newPassword", "PASSWORD_CONFIRMATION",
            "access_token", "refreshToken", "client-secret", "pin", "user[pin]", "user.pin", "card[cvv]", "X-Amz-Signature", "sessionId",
        ).forEach { assertTrue(redaction.isSensitive(it), it) }
    }

    @Test
    fun leaves_ordinary_names_alone() {
        listOf("shippingAddress", "Content-Type", "id", "title", "author", "spinner", "sessions", "", "•").forEach { assertFalse(redaction.isSensitive(it), it) }
    }

    @Test
    fun an_app_adds_and_removes_names() {
        val own = redaction.withNames("nationalId").withNamesContaining("account").showing("nextPageToken")
        assertTrue(own.isSensitive("national_id"))
        assertTrue(own.isSensitive("bankAccountNumber"))
        assertFalse(own.isSensitive("next_page_token"))
        assertTrue(own.isSensitive("pageToken"))
        assertFalse(redaction.isSensitive("nationalId"), "the default is unchanged")
    }

    @Test
    fun a_rule_that_would_match_everything_is_refused() {
        assertFailsWith<IllegalArgumentException> { redaction.withNamesContaining("--") }
    }

    @Test
    fun masks_whole_json_values_at_any_depth() {
        assertEquals(
            """{"user":{"name":"Ana","password":"•••"},"items":[{"token":"•••"},1,true],"secret":"•••","pin":null}""",
            redaction.json("""{"user": {"name": "Ana", "password": "x\"y"}, "items": [{"token": 12}, 1, true], "secret": {"a": [1]}, "pin": null}"""),
        )
    }

    @Test
    fun json_field_names_are_read_with_their_escapes() {
        assertEquals("""{"password":"•••"}""", redaction.json("""{"pass\u0077ord": "hunter2"}"""))
    }

    @Test
    fun says_nothing_about_json_it_cannot_read() {
        listOf(
            """{"password": "hunt""",
            "",
            "<html>password</html>",
            "hunter2",
            "\"eyJhbGciOi\"",
            """{"a":1} {"password":"x"}""",
            "[".repeat(100_000),
            "[".repeat(101) + "]".repeat(101),
        )
            .forEach { assertNull(redaction.json(it), it.take(40)) }
    }

    @Test
    fun masks_queries_and_forms() {
        assertEquals("a=1&password=•••&b=&c", redaction.query("a=1&password=x=y&b=&c"))
        assertEquals("pass%77ord=•••", redaction.query("pass%77ord=x"))
        assertEquals("a=1;token=•••", redaction.query("a=1;token=x"))
        assertEquals("password=•••&a=2", redaction.query("password=ab;cd&a=2"))
        assertEquals("", redaction.query(""))
    }

    @Test
    fun masks_urls() {
        assertEquals("https://•••@api.dev:8080/a?q=1&token=•••#access_token=•••&x=1", redaction.url("https://ana:p@ss@api.dev:8080/a?q=1&token=x#access_token=y&x=1"))
        assertEquals("https://api.dev/@ana?q=a@b", redaction.url("https://api.dev/@ana?q=a@b"))
        assertEquals("/relative?token=•••", redaction.url("/relative?token=x"))
    }

    @Test
    fun masks_urls_inside_text() {
        assertEquals(
            "Request timeout has expired [url=https://a.b/x?page=1&token=••• request_timeout=100 ms]",
            redaction.urlsIn("Request timeout has expired [url=https://a.b/x?page=1&token=abc, request_timeout=100 ms]"),
        )
        assertEquals("<https://a.b/?token=•••>; rel=\"next\"", redaction.urlsIn("<https://a.b/?token=1,2[3]>; rel=\"next\""))
        assertEquals("no link, token=1", redaction.urlsIn("no link, token=1"))
    }

    @Test
    fun masks_urls_inside_json_values() {
        assertEquals(
            """{"photo":"https://a.b/p.jpg?X-Amz-Signature=•••"}""",
            redaction.json("""{"photo": "https://a.b/p.jpg?X-Amz-Signature=f00"}"""),
        )
    }
}
