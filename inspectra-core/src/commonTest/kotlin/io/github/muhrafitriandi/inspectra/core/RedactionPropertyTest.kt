package io.github.muhrafitriandi.inspectra.core

import io.kotest.property.Arb
import io.kotest.property.RandomSource
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Whatever the input looks like, a secret under a sensitive name never comes out. */
class RedactionPropertyTest {
    private val sensitive = listOf("password", "Access_Token", "client-secret", "pin", "x-api-key", "Cookie")
    private val ordinary = listOf("name", "id", "items", "spin", "日本", "a b")

    /** Any JSON, with [SECRET] inside every value of a sensitive field and nowhere else. */
    private fun json(
        random: RandomSource,
        depth: Int,
        secret: Boolean,
    ): JsonElement = when (random.random.nextInt(if (depth == 0) 2 else 4)) {
        0 -> JsonPrimitive(random.random.nextInt().toString() + if (secret) SECRET else "\"\\\n{[")

        1 -> if (secret) JsonPrimitive(SECRET) else JsonPrimitive(random.random.nextDouble())

        2 -> JsonArray(List(random.random.nextInt(4)) { json(random, depth - 1, secret) })

        else -> JsonObject(
            List(random.random.nextInt(5)) {
                val hide = random.random.nextBoolean()
                (if (hide) sensitive else ordinary).random(random.random) to json(random, depth - 1, secret || hide)
            }.toMap(),
        )
    }

    private fun expected(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (name, value) -> if (name in sensitive) JsonPrimitive(Redaction.MASK) else expected(value) })
        is JsonArray -> JsonArray(element.map(::expected))
        else -> element
    }

    @Test
    fun json_hides_the_secrets_and_changes_nothing_else() = runTest {
        checkAll(1_000, arbitrary { JsonArray(listOf(json(it, depth = 5, secret = false))) }) { element ->
            val masked = Redaction.Default.json(element.toString())!!
            assertFalse(SECRET in masked, masked)
            assertEquals(expected(element), Json.parseToJsonElement(masked))
        }
    }

    @Test
    fun urls_hide_the_secrets() = runTest {
        checkAll(1_000, Arb.string(0..12), Arb.string(0..12)) { before, after ->
            val name = sensitive[before.length % sensitive.size]
            // The random text may hold any character except the one that would end the value.
            val value = SECRET + after.filter { it != '&' && it != '#' }
            val url = Redaction.Default.url("https://dev/${before.filter { it !in "?#" }}?a=$before&$name=$value")
            assertFalse(SECRET in url, url)
        }
    }

    @Test
    fun any_text_is_handled() = runTest {
        checkAll(1_000, Arb.string(0..200)) { text ->
            Redaction.Default.json(text)
            Redaction.Default.query(text)
            Redaction.Default.url(text)
        }
    }

    private companion object {
        const val SECRET = "s3cr3t"
    }
}
