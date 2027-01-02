package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals

class PersonalDataTest {
    private val all = PersonalKind.entries.toSet()

    private fun hide(call: NetworkCall, hidden: Set<PersonalKind> = all) = PersonalData().run { hide(call, hidden) to found.mapKeys { it.key.title } }

    private fun hideBody(text: String, hidden: Set<PersonalKind> = all) = hide(call(responseBody = bodyOf(text)), hidden).first.responseBody?.text

    @Test
    fun hides_what_looks_personal_wherever_it_is() {
        val personal = call(
            url = "https://a.b/users?email=ana%40x.id&page=1",
            headers = listOf("X-User-Phone" to "0812", "Accept" to "*/*"),
            body = bodyOf("full_name=Ana+B&qty=2"),
            responseBody = bodyOf("""{"items":[{"id":1,"userEmail":"budi@x.id"}],"lat":-6.2}"""),
        )
        val (hidden, found) = hide(personal)
        assertEquals("https://a.b/users?email=•••&page=1", hidden.url)
        assertEquals(listOf("X-User-Phone" to "•••", "Accept" to "*/*"), hidden.requestHeaders)
        assertEquals("full_name=•••&qty=2", hidden.requestBody.text)
        assertEquals("""{"items":[{"id":1,"userEmail":"•••"}],"lat":"•••"}""", hidden.responseBody?.text)
        assertEquals(
            mapOf(
                "Email address" to setOf("ana@x.id", "budi@x.id"),
                "Phone number" to setOf("0812"),
                "Name of a person" to setOf("Ana B"),
                "Location" to setOf("-6.2"),
            ),
            found,
        )
    }

    @Test
    fun shows_what_someone_wants_to_show() {
        val text = """{"email":"a@b.c","phone":"1"}"""
        assertEquals("""{"email":"a@b.c","phone":"•••"}""", hideBody(text, all - PersonalKind.Email))
        assertEquals(text, hideBody(text, emptySet()))
    }

    @Test
    fun leaves_everything_else_as_it_is() {
        val ordinary = """{"name":"Kopi","price":1.50,"emailVerified":true,"phone":null,"email":"","ipAddress":"1.2.3.4","latency":3,"mobileApp":"x"}"""
        assertEquals(ordinary, hideBody(ordinary))
        assertEquals("not json", hideBody("not json"))
        assertEquals(call(), hide(call()).first)
    }

    @Test
    fun hides_all_parts_of_an_address() {
        assertEquals(
            """{"address":{"city":"•••","floor":"•••","main":true},"phones":["•••","•••"]}""",
            hideBody("""{"address":{"city":"Jakarta","floor":3,"main":true},"phones":["1","2"]}"""),
        )
        assertEquals("""{"phone":{"brand":{"name":"x"}}}""", hideBody("""{"phone":{"brand":{"name":"x"}}}"""), "more than a value")
    }

    @Test
    fun what_was_masked_already_is_not_counted() = assertEquals(emptyMap(), hide(call(responseBody = bodyOf("""{"email":"•••"}"""))).second)
}
