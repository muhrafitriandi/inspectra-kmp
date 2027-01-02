package io.github.muhrafitriandi.inspectra.network

import io.github.muhrafitriandi.inspectra.core.Redaction
import io.github.muhrafitriandi.inspectra.core.ToolStorage
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CollectionsTest {
    private val files = mutableMapOf<String, String>()

    private val storage = object : ToolStorage {
        override fun names() = files.keys.toList()

        override fun read(name: String) = files[name]

        override fun write(name: String, text: String) {
            files[name] = text
        }

        override fun delete(name: String) {
            files -= name
        }
    }

    private val network = started()
    private val collections = network.collections
    private val all get() = collections.all.value.orEmpty()

    /** Everything happens at once, without other threads. */
    private fun started() = NetworkTool(mocking = null, NetworkTool.Limits(), Dispatchers.Unconfined).apply { start(storage) }

    private fun NetworkTool.make(
        url: String,
        status: Int = 200,
        isMocked: Boolean = false,
    ) = record("GET", url, emptyList(), ByteArray(0), mock = if (isMocked) MockAnswer() else null).run {
        responded(status, emptyList())
        finished()
    }

    private fun kinds(collection: CallCollection) = collection.calls.map { it.call.kind }

    @Test
    fun an_endpoint_is_a_path_without_its_ids() {
        assertEquals("/v2/menu/{id}/items", endpointOf("/v2/menu/101/items"))
        assertEquals("/V1.2/orders/{id}", endpointOf("/V1.2/orders/3f2a-99"))
        assertEquals("/orders/latest", endpointOf("/orders/latest"))
    }

    @Test
    fun collects_each_kind_of_call_once() {
        val id = collections.add(CallCollection(0, "Sprint"))!!.id
        network.make("https://a.b/menu/1")
        assertEquals(emptyList(), all.single().calls, "not before someone turns it on")
        collections.collectInto(id)
        network.make("https://a.b/menu/1")
        network.make("https://a.b/menu/2")
        network.make("https://a.b/menu/2", 404)
        network.make("https://a.b/menu/2", 500, isMocked = true)
        network.record("GET", "https://a.b/lost", emptyList(), null).failed(IllegalStateException("no network"))
        network.record("GET", "https://a.b/open", emptyList(), null)
        assertEquals(listOf("GET /menu/{id} 200", "GET /menu/{id} 404"), kinds(all.single()))
        assertEquals(listOf(1L, 2L), all.single().calls.map { it.id })
    }

    @Test
    fun one_collects_at_a_time() {
        val (first, second) = List(2) { collections.add(CallCollection(0, "Sprint"))!! }
        assertEquals(listOf("Sprint (2)", "Sprint"), all.map { it.name })
        collections.collectInto(first.id)
        collections.collectInto(second.id)
        assertEquals(listOf(second.id), all.filter { it.isCollecting }.map { it.id })
        collections.collectInto(null)
        assertTrue(all.none { it.isCollecting })
    }

    @Test
    fun they_survive_a_restart() {
        val id = collections.add(CallCollection(0, "Sprint", "note", listOf("a")).plus(listOf(call(responseBody = bodyOf("""{"a":1.50}"""))), "Menu"))!!.id
        collections.add(CallCollection(0, "Other"))
        collections.collectInto(id)
        assertEquals(all, started().collections.all.value)
        collections.delete(id)
        assertEquals(listOf("Other"), started().collections.all.value?.map { it.name })
        assertEquals(1, files.size)
    }

    @Test
    fun one_that_cannot_be_read_does_not_take_the_others_with_it() {
        collections.add(CallCollection(0, "Good"))
        files["collection-9"] = "{"
        files["something"] = "else"
        val again = started().collections
        assertEquals(listOf("Good"), again.all.value?.map { it.name })
        assertEquals("{", files["collection-9"], "nothing is thrown away")
    }

    @Test
    fun taking_a_change_back_keeps_what_was_collected_since() {
        val id = collections.add(CallCollection(0, "Sprint").plus(listOf(call(url = "https://a.b/x"), call(url = "https://a.b/y"))))!!.id
        collections.collectInto(id)
        val change = assertNotNull(collections.change(id) { it.copy(calls = it.calls.drop(1)) })
        network.make("https://a.b/new")
        collections.undo(change)
        assertEquals(listOf("GET /x 200", "GET /y 200", "GET /new 200"), kinds(all.single()))
        assertEquals(3, all.single().calls.map { it.id }.distinct().size)
    }

    @Test
    fun a_deleted_one_comes_back() {
        val id = collections.add(CallCollection(0, "Sprint"))!!.id
        collections.collectInto(id)
        val before = all
        val deleted = assertNotNull(collections.delete(id))
        assertEquals(emptyList(), all)
        network.make("https://a.b/new")
        collections.undo(deleted)
        assertEquals(before, all)
        assertNull(collections.delete(99))
    }

    @Test
    fun does_nothing_until_it_is_started() {
        val idle = NetworkTool(mocking = null, NetworkTool.Limits(), Dispatchers.Unconfined).collections
        assertNull(idle.add(CallCollection(0, "x")))
        assertNull(idle.all.value)
    }

    @Test
    fun saves_one_example_of_each_or_all() {
        val calls = listOf(call(url = "https://a.b/x/1", id = 3), call(url = "https://a.b/x/2", id = 2), call(url = "https://a.b/y", id = 1))
        val form = SaveForm(calls, null)
        assertEquals(2, form.toSave(null).size)
        assertEquals(1, form.toSave(CallCollection(1, "x").plus(listOf(call(url = "https://a.b/y")))).size)
        form.isOneOfEach = false
        assertEquals(3, form.toSave(null).size)
    }

    @Test
    fun a_shared_collection_is_masked_again() {
        // Typed by someone, so nothing has masked it yet.
        val typed = SavedCall(call(url = "https://a.b/x?token=abc", responseBody = bodyOf("""{"pin":"abc","accountNo":"abc"}""")), "Login")
        val form = ShareForm(CallCollection(1, "Sprint", "note", listOf("a"), calls = listOf(typed)))
        val text = form.output(Masking(Redaction.Default.withNames("accountNo"))).file.text
        assertTrue("abc" !in text, text)
        val read = CollectionFile.read(text).collection
        assertEquals(listOf("Sprint", "note", listOf("a"), "Login"), listOf(read.name, read.note, read.labels, read.calls.single().group))
    }

    @Test
    fun knows_the_secret_names_of_every_client() {
        network.record("GET", "https://a.b", emptyList(), null, redaction = Redaction.Default.withNames("one"))
        network.record("GET", "https://a.b", emptyList(), null, redaction = Redaction.Default.withNamesContaining("two"))
        assertEquals(listOf(true, true, true, false), listOf("one", "numberTwo", "token", "three").map(network.redaction::isSensitive))
    }
}
