package io.github.muhrafitriandi.inspectra.network

import kotlin.test.Test
import kotlin.test.assertEquals

class ImportTest {
    private fun saved(path: String, body: String) = SavedCall(call(url = "https://a.b$path", responseBody = bodyOf(body)))

    private fun form(calls: List<SavedCall> = emptyList(), mocks: List<Mock> = emptyList()) = ImportForm(ImportFile("x", CallCollection(0, "x", calls = calls), mocks, hidden = 0))

    private val target = CallCollection(1, "Mine").plusSaved(listOf(saved("/same/1", """{"a":1}"""), saved("/other", """{"a":1}""")))
    private val calls = form(listOf(saved("/same/2", "{ \"a\": 1 }"), saved("/other", """{"a":2}"""), saved("/new", "{}")))

    private fun bodies(collection: CallCollection) = collection.calls.map { it.call.address.path to it.call.responseBody?.text }

    @Test
    fun marks_what_is_here_already() {
        assertEquals(listOf(Match.Same, Match.Different, Match.New), calls.matches(target))
        assertEquals(List(3) { Match.New }, calls.matches(null as CallCollection?))
    }

    @Test
    fun takes_what_someone_chose() {
        val mine = bodies(target)
        assertEquals(mine + ("/new" to "{}"), bodies(calls.into(target)))
        calls.conflict = Conflict.Both
        assertEquals(mine + ("/other" to """{"a":2}""") + ("/new" to "{}"), bodies(calls.into(target)))
        calls.conflict = Conflict.Theirs
        assertEquals(listOf(mine.first(), "/other" to """{"a":2}""", "/new" to "{}"), bodies(calls.into(target)))
    }

    @Test
    fun mocks_come_in_switched_off_unless_someone_wants_it() {
        fun mock(
            id: Long,
            url: String,
            status: Int,
            isOn: Boolean = true,
        ) = Mock(id, isOn, url = url, answer = MockAnswer(status = status))
        val mine = listOf(mock(1, "/same", 200), mock(2, "/other", 200))
        val form = form(mocks = listOf(mock(1, "/same", 200), mock(2, "/other", 500), mock(3, "/new", 200), mock(4, "/off", 200, isOn = false)))
        assertEquals(listOf(Match.Same, Match.Different, Match.New, Match.New), form.matches(mine))
        assertEquals(
            listOf(mock(5, "/new", 200, false), mock(6, "/off", 200, false)).map { it.copy(id = 0) } + mine,
            form.into(mine).map {
                if (it.id >
                    2
                ) {
                    it.copy(id = 0)
                } else {
                    it
                }
            },
        )
        form.turnsOn = true
        form.conflict = Conflict.Theirs
        assertEquals(listOf("/other" to true, "/new" to true, "/off" to false, "/same" to true), form.into(mine).map { it.url to it.isOn })
        assertEquals(4, form.into(mine).map { it.id }.distinct().size)
    }

    @Test
    fun a_failure_is_the_same_whatever_its_response_would_be() {
        val mine = listOf(Mock(1, url = "/x", answer = MockAnswer(MockFailure.Timeout, status = 500)))
        assertEquals(listOf(Match.Same), form(mocks = listOf(Mock(1, url = "/x", answer = MockAnswer(MockFailure.Timeout)))).matches(mine))
    }
}
