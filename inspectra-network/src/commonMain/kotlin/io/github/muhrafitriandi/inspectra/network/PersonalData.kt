package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * What looks personal by its name. That is fine on the phone of the person who tests, but not in a chat. It can only judge by the
 * name, so it finds neither everything nor only what is personal.
 *
 * @property parts of a name, without case and punctuation.
 */
internal enum class PersonalKind(
    val title: String,
    private val names: Set<String>,
    private val parts: Set<String> = emptySet(),
) {
    Email("Email address", emptySet(), setOf("email")),
    Phone("Phone number", setOf("mobile", "msisdn", "whatsapp"), setOf("phone", "mobilenumber")),
    Person(
        "Name of a person",
        setOf("firstname", "lastname", "fullname", "surname", "middlename", "givenname", "familyname"),
        setOf("customername", "recipientname", "holdername"),
    ),
    Address(
        "Address",
        setOf("address", "zip"),
        setOf("street", "postcode", "postalcode", "zipcode", "homeaddress", "shippingaddress", "billingaddress", "deliveryaddress", "addressline"),
    ),
    Location("Location", setOf("lat", "lng", "lon"), setOf("latitude", "longitude")),
    Birth("Date of birth", setOf("dob"), setOf("birthdate", "birthday", "dateofbirth")),
    Identity("Number of a document or an account", setOf("ssn", "nik", "iban", "npwp"), setOf("passportnumber", "nationalid", "idnumber", "accountnumber", "cardnumber", "taxid")),
    ;

    companion object {
        fun of(name: String): PersonalKind? {
            val plain = name.filter { it.isLetterOrDigit() }.lowercase()
            return entries.firstOrNull { kind -> plain in kind.names || kind.parts.any { it in plain } }
        }
    }
}

/**
 * What was found, with its values.
 *
 * @property hasStandIns puts a value of the same type in the place of a hidden one, instead of the mask.
 */
internal class PersonalData(private val hasStandIns: Boolean = false) {
    private val values = linkedMapOf<PersonalKind, MutableSet<String>>()
    val found: Map<PersonalKind, Set<String>> get() = values.toList().sortedBy { it.first }.toMap()

    /** [call] without the values of the [hidden] kinds. Also remembers what it finds, hidden or not. */
    fun hide(call: NetworkCall, hidden: Set<PersonalKind>): NetworkCall {
        fun pairs(pairs: List<Pair<String, String>>) = pairs.map { (name, value) -> name to hide(name, value, hidden) }

        fun body(body: NetworkBody): NetworkBody {
            val text = body.text ?: return body
            val json = jsonOrNull(text)
            return body.copy(text = if (json == null) form(text, hidden) else hide(json, hidden).toString())
        }
        val query = call.address.query
        return call.copy(
            url = if (query.isEmpty()) call.url else call.url.replace("?$query", "?${form(query, hidden)}"),
            requestHeaders = pairs(call.requestHeaders),
            requestBody = body(call.requestBody),
            responseHeaders = pairs(call.responseHeaders),
            responseBody = call.responseBody?.let(::body),
        )
    }

    /** Not in the address, which would then fit another call. */
    fun hide(mock: Mock, hidden: Set<PersonalKind>): Mock {
        val json = jsonOrNull(mock.answer.body)
        val body = if (json == null) form(mock.answer.body, hidden) else jsonLines(hide(json, hidden)).joinToString("\n") { it.text }
        return mock.copy(answer = mock.answer.copy(headers = mock.answer.headers.map { (name, value) -> name to hide(name, value, hidden) }, body = body))
    }

    private fun standIn(value: JsonPrimitive) = when {
        !hasStandIns -> JsonPrimitive(Redaction.MASK)
        value.isString -> JsonPrimitive("hidden")
        else -> JsonPrimitive(0)
    }

    private fun hide(
        name: String,
        value: String,
        hidden: Set<PersonalKind>,
    ): String {
        if (value.isBlank() || value == Redaction.MASK) return value
        val kind = PersonalKind.of(name) ?: return value
        values.getOrPut(kind) { linkedSetOf() } += value
        return if (kind in hidden) Redaction.MASK else value
    }

    /** `a=1&b=2`, as in a query or a form. */
    private fun form(text: String, hidden: Set<PersonalKind>) = text.split('&').joinToString("&") { pair ->
        val name = pair.substringBefore('=')
        val value = queryParameters(pair).firstOrNull()?.second.orEmpty()
        if ('=' !in pair || hide(name, value, hidden) == value) pair else "$name=${Redaction.MASK}"
    }

    private fun hide(element: JsonElement, hidden: Set<PersonalKind>): JsonElement = when (element) {
        is JsonObject -> JsonObject(element.mapValues { (name, value) -> hide(name, value, hidden) })
        is JsonArray -> JsonArray(element.map { hide(it, hidden) })
        is JsonPrimitive -> element
    }

    private fun hide(
        name: String,
        value: JsonElement,
        hidden: Set<PersonalKind>,
    ): JsonElement = when {
        // `"emailVerified": true` gives nobody away.
        value is JsonPrimitive && (value is JsonNull || value.type == FieldType.YesNo) -> value

        value is JsonPrimitive -> if (hide(name, value.content, hidden) == value.content) value else standIn(value)

        // A list of phone numbers, or an address with its parts.
        PersonalKind.of(name) != null && value.children().all { (_, child) -> child is JsonPrimitive } ->
            if (value is JsonArray) {
                JsonArray(value.map { hide(name, it, hidden) })
            } else {
                JsonObject((value as JsonObject).mapValues { (_, child) -> hide(name, child, hidden) })
            }

        else -> hide(value, hidden)
    }
}
