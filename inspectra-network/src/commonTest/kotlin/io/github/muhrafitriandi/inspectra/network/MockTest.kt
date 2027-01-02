package io.github.muhrafitriandi.inspectra.network

import io.kotest.property.Arb
import io.kotest.property.arbitrary.Codepoint
import io.kotest.property.arbitrary.of
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class MockTest {
    private fun matches(pattern: String, url: String) = Mock(1, url = pattern).matches("GET", url, null)

    @Test
    fun a_url_matches_whatever_its_query_is() {
        assertTrue(matches("https://a.b/users", "https://a.b/users"))
        assertTrue(matches("https://a.b/users", "https://a.b/users?page=1#top"))
        assertTrue(matches("https://A.b/users", "https://a.b/users"))
        assertFalse(matches("https://a.b/users", "https://a.b/users/1"))
        assertFalse(matches("https://a.b/users", "https://a.b/user"))
        assertFalse(matches("", "https://a.b/"))
    }

    @Test
    fun a_star_stands_for_any_text() {
        assertTrue(matches("*/users/*", "https://a.b/users/12/orders"))
        assertTrue(matches("*/users/*/orders", "https://a.b/users/12/orders"))
        assertTrue(matches("*", "https://a.b/"))
        assertTrue(matches("*a*a*", "https://a.b/a"))
        assertFalse(matches("*/users/*/orders", "https://a.b/users/orders"))
        assertFalse(matches("https://a.(b|c)/", "https://a.b/"), "nothing else is special")
    }

    @Test
    fun parameters_in_the_pattern_must_be_there_in_any_order() {
        assertTrue(matches("*/users?page=2", "https://a.b/users?sort=up&page=2"))
        assertTrue(matches("*/users?page=*&sort=up", "https://a.b/users?sort=up&page=7"))
        assertFalse(matches("*/users?page=2", "https://a.b/users?page=21"))
        assertFalse(matches("*/users?page=2", "https://a.b/users"))
    }

    @Test
    fun a_path_fits_every_server() {
        assertTrue(matches("/v1/users", "https://a.b/v1/users"))
        assertTrue(matches("/v1/users", "https://ana:x@other.b:8080/v1/users?page=1"))
        assertTrue(matches("/v1/users/*", "https://a.b/v1/users/12"))
        assertTrue(matches("/users?page=2", "https://a.b/users?sort=up&page=2"))
        assertTrue(matches("/", "https://a.b"))
        assertFalse(matches("/users", "https://a.b/v1/users"), "it starts where the path does")
    }

    @Test
    fun method_and_body_narrow_it_down() {
        val mock = Mock(1, method = "POST", url = "*/graphql", bodyContains = "query Users")
        assertTrue(mock.matches("post", "https://a.b/graphql", "{query Users}".encodeToByteArray()))
        assertFalse(mock.matches("GET", "https://a.b/graphql", "{query Users}".encodeToByteArray()))
        assertFalse(mock.matches("POST", "https://a.b/graphql", "{query Orders}".encodeToByteArray()))
        assertFalse(mock.matches("POST", "https://a.b/graphql", null), "a body that can't be read doesn't match")
    }

    @Test
    fun stars_agree_with_a_regular_expression() = runTest {
        checkAll(2_000, Arb.string(0..6, Arb.of("ab*".map { Codepoint(it.code) })), Arb.string(0..8, Arb.of("ab".map { Codepoint(it.code) }))) { pattern, text ->
            val expected = Regex(pattern.replace("*", ".*")).matches(text)
            assertEquals(expected, matches(pattern, text), "$pattern on $text")
        }
    }

    @Test
    fun a_mock_from_a_call_gives_the_same_answer_without_what_was_masked() {
        val call = NetworkCall(
            id = 9,
            method = "POST",
            url = "https://•••@a.b/users?token=•••&page=1",
            startedAt = Instant.DISTANT_PAST,
            requestHeaders = emptyList(),
            requestBody = NetworkBody(null, 0, null),
            status = 422,
            responseHeaders = listOf("Content-Type" to "application/json", "Set-Cookie" to "•••", "content-length" to "9", "Content-Encoding" to "gzip", "ETag" to "x"),
            responseBody = NetworkBody("""{"a":1}""", 7, null),
            outcome = Outcome.Done,
        )
        val answer = MockAnswer(status = 422, headers = listOf("Content-Type" to "application/json"), body = "{\n  \"a\": 1\n}")
        assertEquals(Mock(3, method = "POST", url = "/users", answer = answer), call.toMock(3))
        assertTrue(call.toMock(3).matches("POST", "https://ana:x@a.b/users?token=secret", null))
    }

    @Test
    fun a_mock_from_a_failed_call_fails_too() {
        val call = NetworkCall(1, "GET", "https://a.b/", Instant.DISTANT_PAST, emptyList(), NetworkBody(null, 0, null), outcome = Outcome.Failed("x"))
        assertEquals(MockFailure.NoConnection, call.toMock(1).answer.failure)
    }
}
