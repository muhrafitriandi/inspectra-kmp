package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class PlayBackTest {
    private val files = mutableMapOf<String, String>()
    private val reads = mutableListOf<String>()

    private val storage = object : ToolStorage {
        override fun names() = files.keys.toList()

        override fun read(name: String) = files[name].also { reads += name }

        override fun write(name: String, text: String) {
            files[name] = text
        }

        override fun delete(name: String) {
            files -= name
        }
    }

    private fun started(): NetworkTool {
        val mocking = MockingTool(Dispatchers.Unconfined)
        return NetworkTool(mocking, NetworkTool.Limits(), Dispatchers.Unconfined).apply {
            mocking.start(storage)
            start(storage)
        }
    }

    private fun saved(
        answer: String,
        url: String = "https://a.b/orders",
        body: String = "",
        method: String = "GET",
        minute: Int = 0,
        id: Long = 0,
    ) = SavedCall(
        call(method, url, body = bodyOf(body), responseBody = bodyOf(answer), id = id).copy(startedAt = Instant.fromEpochSeconds(1_000_000) + minute.minutes),
    )

    private fun collection(vararg calls: SavedCall) = CallCollection(0, "Sprint").plusSaved(calls.toList())

    private fun CallCollection.answer(
        url: String = "https://a.b/orders",
        body: String = "",
        method: String = "GET",
    ) = answerTo(method, url, body.encodeToByteArray())?.body

    @Test
    fun method_and_path_have_to_be_the_same() {
        val all = collection(saved("\"one\"", "https://a.b/menu/1"), saved("\"post\"", "https://a.b/menu/1", method = "POST"))
        assertEquals("\"one\"", all.answer("https://other.b/menu/1?x=1"))
        assertEquals("\"post\"", all.answer("https://a.b/menu/1", method = "post"))
        assertNull(all.answer("https://a.b/menu/2"))
        assertNull(all.answer("https://a.b/menu/1", method = "DELETE"))
    }

    @Test
    fun the_server_then_the_query_then_the_body_then_the_time_decide() {
        val all = collection(
            saved("\"newest\"", "https://dev.a.b/orders?page=9", """{"a":9}""", minute = 9),
            saved("\"server\"", "https://a.b/orders?page=9", """{"a":9}""", minute = 5),
            saved("\"query\"", "https://a.b/orders?page=1&sort=up", """{"a":9}""", minute = 1),
            saved("\"body\"", "https://a.b/orders?page=1&sort=up", """{"a":1,"b":2}"""),
        )
        assertEquals("\"body\"", all.answer("https://a.b/orders?sort=up&page=1", """{ "b": 2, "a": 1 }"""))
        assertEquals("\"query\"", all.answer("https://a.b/orders?sort=up&page=1", """{"a":5}"""))
        assertEquals("\"server\"", all.answer("https://a.b/orders"))
        assertEquals("\"newest\"", all.answer("https://x.y/orders"))
    }

    @Test
    fun a_masked_value_in_the_request_fits_every_other() {
        val all = collection(
            saved("\"wanted\"", "https://a.b/login?key=•••", """{"user":"ana","pin":"•••"}"""),
            saved("\"other\"", "https://a.b/login?key=•••", """{"user":"budi","pin":"•••"}""", minute = 1),
        )
        assertEquals("\"wanted\"", all.answer("https://a.b/login?key=5", """{"user":"ana","pin":"1234"}"""))
    }

    @Test
    fun an_answer_that_is_not_complete_comes_from_the_server() {
        val hidden = saved("""{"token":"•••"}""")
        assertNull(collection(hidden).answer())
        assertNull(collection(saved("1"), hidden.copy(call = hidden.call.copy(startedAt = Instant.fromEpochSeconds(9_000_000)))).answer(), "the best one decides, not the next one")
        assertEquals("""{"token":"•••"}""", collection(hidden.copy(isPlayedAnyway = true)).answer())

        fun why(change: NetworkCall.() -> NetworkCall) = SavedCall(saved("1").call.change()).whyNotPlayed
        assertNull(why { this })
        assertNull(why { copy(responseBody = NetworkBody(null, 0, null), status = 204) })
        assertEquals("the server only said that nothing changed", why { copy(status = 304) })
        assertEquals("the body wasn't kept", why { copy(responseBody = NetworkBody(null, 9_000_000, "Too large to keep")) })
        assertEquals("the answer didn't arrive completely", why { copy(outcome = Outcome.Failed("reset")) })
        assertNotNull(why { copy(outcome = Outcome.Stopped) })
        assertNotNull(why { copy(status = 101) })
        assertNotNull(SavedCall(saved("1").call.copy(status = 101), isPlayedAnyway = true).whyNotPlayed, "no client could take it")
    }

    @Test
    fun plays_what_the_server_said_word_for_word() {
        val call = saved("""{"price":1.50,"id":12345678901234567890}""").call.copy(
            status = 422,
            responseHeaders = listOf("Content-Type" to "application/json; charset=latin1", "Content-Length" to "9", "ETag" to "1", "Set-Cookie" to "•••", "X-Page" to "2"),
        )
        val answer = assertNotNull(collection(SavedCall(call)).answerTo("GET", "https://a.b/orders", null))
        assertEquals("""{"price":1.50,"id":12345678901234567890}""", answer.body)
        assertEquals(422, answer.status)
        assertEquals(listOf("Content-Type" to "application/json", "X-Page" to "2"), answer.headers)
        assertEquals("Sprint", answer.playedFrom)
        val lost = SavedCall(call("GET", "https://a.b/orders", status = null, outcome = Outcome.Failed("SocketTimeoutException: timeout")))
        assertEquals(MockFailure.Timeout, collection(lost).answerTo("GET", "https://a.b/orders", null)?.failure)
    }

    @Test
    fun a_mock_goes_first_and_the_server_gets_the_rest() = runTest {
        val network = started()
        val mocking = assertNotNull(network.mocking)
        val id = network.collections.add(collection(saved("\"played\""), saved("\"menu\"", "https://a.b/menu")))!!.id

        suspend fun answer(url: String) = network.answerTo("GET", url, null)?.body
        assertNull(answer("https://a.b/orders"), "not before someone turns it on")
        network.playBack.play(id)
        assertEquals("PLAY" to "Playing back Sprint", mocking.buttonNote.value to mocking.status.value?.text)
        mocking.save(Mock(1, url = "/orders", answer = MockAnswer(body = "\"mock\"")))
        assertEquals(listOf("\"mock\"", "\"menu\"", null), listOf("orders", "menu", "users").map { answer("https://a.b/$it") })
        assertEquals("PLAY" to "Playing back Sprint, 1 mock on", mocking.buttonNote.value to mocking.status.value?.text)
        network.playBack.play(null)
        assertEquals("MOCK" to "1 mock on", mocking.buttonNote.value to mocking.status.value?.text)
        assertNull(answer("https://a.b/menu"))
    }

    @Test
    fun it_goes_on_after_a_restart() = runTest {
        val first = started()
        val id = first.collections.add(collection(saved("1").copy(isPlayedAnyway = true)))!!.id
        first.playBack.play(id)
        val second = started()
        assertEquals("1", second.answerTo("GET", "https://a.b/orders", null)?.body)
        assertEquals(id, second.playBack.current.value?.id)
        assertTrue(second.collections.find(id)!!.calls.single().isPlayedAnyway)
        second.playBack.play(null)
        assertNull(started().answerTo("GET", "https://a.b/orders", null))
    }

    @Test
    fun the_first_calls_wait_until_everything_is_read() = runTest {
        started().run { playBack.play(collections.add(collection(saved("1")))!!.id) }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val mocking = MockingTool(dispatcher)
        val network = NetworkTool(mocking, NetworkTool.Limits(), dispatcher)
        mocking.start(storage)
        network.start(storage)
        assertNull(network.collections.all.value)
        assertEquals("1", network.answerTo("GET", "https://a.b/orders", null)?.body)
    }

    @Test
    fun a_broken_storage_does_not_hold_up_the_app() = runTest {
        val broken = object : ToolStorage by storage {
            override fun names() = error("The disk is broken")
        }
        files["play-back"] = "1"
        val mocking = MockingTool(Dispatchers.Unconfined)
        val network = NetworkTool(mocking, NetworkTool.Limits(), Dispatchers.Unconfined)
        mocking.start(storage)
        network.start(broken)
        assertNull(network.answerTo("GET", "https://a.b/orders", null))
    }

    @Test
    fun without_mocking_nothing_is_played() = runTest {
        started().run { playBack.play(collections.add(collection(saved("1")))!!.id) }
        val alone = NetworkTool(mocking = null, NetworkTool.Limits(), Dispatchers.Unconfined).apply { start(storage) }
        assertNull(alone.answerTo("GET", "https://a.b/orders", null))
    }

    @Test
    fun a_played_call_is_marked_and_never_collected() = runTest {
        val network = started()
        val id = network.collections.add(collection(saved("1")))!!.id
        network.playBack.play(id)
        network.collections.collectInto(id)
        listOf("https://a.b/orders", "https://a.b/new").forEach { url ->
            val answer = network.answerTo("GET", url, null)
            network.record("GET", url, emptyList(), ByteArray(0), mock = answer).run {
                responded(answer?.status ?: 500, emptyList())
                finished()
            }
        }
        val (new, played) = network.calls.value
        assertEquals(listOf(true to "Sprint", false to null), listOf(played, new).map { it.isMocked to it.playedFrom })
        assertTrue("Answered by" to "The collection Sprint, not the server" in played.general())
        assertEquals(listOf("/orders", "/new"), network.collections.find(id)!!.calls.map { it.call.address.path })
    }

    @Test
    fun an_imported_file_cannot_ask_for_it() {
        val stored = CollectionFile.write(collection(saved("""{"token":"•••"}""").copy(isPlayedAnyway = true)), isStored = true)
        assertTrue(CollectionFile.read(stored).collection.calls.single().isPlayedAnyway)
        val shared = CollectionFile.write(CollectionFile.read(stored).collection)
        assertTrue("playedAnyway" !in shared)
    }
}
