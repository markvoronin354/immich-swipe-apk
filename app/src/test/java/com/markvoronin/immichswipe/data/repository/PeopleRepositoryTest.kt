package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.data.api.CreateFaceRequest
import com.markvoronin.immichswipe.data.api.DeleteFaceRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.PeopleResponse
import com.markvoronin.immichswipe.data.api.PersonRequest
import com.markvoronin.immichswipe.data.api.ReassignFaceRequest
import com.markvoronin.immichswipe.domain.model.AssetFace
import com.markvoronin.immichswipe.domain.model.Person
import com.markvoronin.immichswipe.testutil.RecordedCall
import com.markvoronin.immichswipe.testutil.fake
import com.markvoronin.immichswipe.testutil.testSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class PeopleRepositoryTest {

    private fun repo(handler: (String, List<Any?>) -> Any?): Pair<PeopleRepository, MutableList<RecordedCall>> {
        val calls = mutableListOf<RecordedCall>()
        val api = fake<ImmichApi>(calls) { name, args -> handler(name, args) }
        return PeopleRepository(testSessionManager(), api) to calls
    }

    @Test
    fun `faces come back as the server sent them`() = runBlocking {
        val face = AssetFace("f1", 1000, 500, 100, 50, 300, 250, Person("p1", "Ann"))
        val (repo, calls) = repo { _, _ -> listOf(face) }

        assertEquals(listOf(face), repo.getFaces("a1").getOrThrow())
        assertEquals(listOf<Any?>("a1"), calls.single { it.name == "getFaces" }.args)
    }

    @Test
    fun `every page of people is read`() = runBlocking {
        val (repo, calls) = repo { _, args ->
            when (args[1] as Int) {
                1 -> PeopleResponse(listOf(Person("p1", "Ann")), hasNextPage = true)
                else -> PeopleResponse(listOf(Person("p2", "Bob")), hasNextPage = false)
            }
        }

        assertEquals(listOf("p1", "p2"), repo.getAllPeople().getOrThrow().map { it.id })
        assertEquals(2, calls.count { it.name == "getPeople" })
    }

    @Test
    fun `a server that leaves the paging out gives one page`() = runBlocking {
        val (repo, calls) = repo { _, _ -> PeopleResponse(people = listOf(Person("p1", "Ann"))) }

        assertEquals(listOf("p1"), repo.getAllPeople().getOrThrow().map { it.id })
        assertEquals(1, calls.count { it.name == "getPeople" })
    }

    @Test
    fun `a page without people ends the loop even when the server says there is more`() = runBlocking {
        val (repo, calls) = repo { _, _ -> PeopleResponse(people = null, hasNextPage = true) }

        assertTrue(repo.getAllPeople().getOrThrow().isEmpty())
        assertEquals(1, calls.count { it.name == "getPeople" })
    }

    @Test
    fun `a new person is created with a trimmed name`() = runBlocking {
        val (repo, calls) = repo { _, _ -> Person("p9", "Cat") }

        assertEquals(Person("p9", "Cat"), repo.createPerson("  Cat ").getOrThrow())
        assertEquals(listOf<Any?>(PersonRequest("Cat")), calls.single { it.name == "createPerson" }.args)
    }

    @Test
    fun `renaming sends the person's id and the trimmed name`() = runBlocking {
        val (repo, calls) = repo { _, _ -> Person("p1", "Anna") }

        assertTrue(repo.renamePerson("p1", " Anna ").isSuccess)
        assertEquals(listOf<Any?>("p1", PersonRequest("Anna")), calls.single { it.name == "updatePerson" }.args)
    }

    // The server reads the URL's id as the person and the body's id as the face, the opposite of what the path suggests.
    @Test
    fun `giving a face to a person puts the person in the path and the face in the body`() = runBlocking {
        val (repo, calls) = repo { _, _ -> Response.success(Unit) }

        assertTrue(repo.assignFace(faceId = "face1", personId = "person1").isSuccess)
        assertEquals(
            listOf<Any?>("person1", ReassignFaceRequest("face1")),
            calls.single { it.name == "reassignFace" }.args
        )
    }

    @Test
    fun `removing a face is a soft removal`() = runBlocking {
        val (repo, calls) = repo { _, _ -> Response.success(Unit) }

        assertTrue(repo.deleteFace("face1").isSuccess)
        assertEquals(listOf<Any?>("face1", DeleteFaceRequest(force = false)), calls.single { it.name == "deleteFace" }.args)
    }

    @Test
    fun `a drawn face is sent with its box in the given pixel space`() = runBlocking {
        val (repo, calls) = repo { _, _ -> Response.success(Unit) }

        assertTrue(repo.createFace("a1", "p1", 1000, 500, 100, 120, 200, 220).isSuccess)
        assertEquals(
            listOf<Any?>(CreateFaceRequest("a1", "p1", 1000, 500, 100, 120, 200, 220)),
            calls.single { it.name == "createFace" }.args
        )
    }

    @Test
    fun `an unsuccessful response becomes a failure carrying the http code`() = runBlocking {
        val refused = Response.error<Unit>(403, "".toResponseBody())
        val (repo, _) = repo { _, _ -> refused }

        assertEquals(403, (repo.assignFace("f1", "p1").exceptionOrNull() as HttpException).code())
        assertEquals(403, (repo.deleteFace("f1").exceptionOrNull() as HttpException).code())
        assertEquals(403, (repo.createFace("a1", "p1", 1, 1, 0, 0, 1, 1).exceptionOrNull() as HttpException).code())
    }

    @Test
    fun `a thrown error becomes a failure`() = runBlocking {
        val (repo, _) = repo { _, _ -> throw java.io.IOException("offline") }

        assertTrue(repo.getFaces("a1").isFailure)
        assertTrue(repo.getAllPeople().isFailure)
        assertTrue(repo.createPerson("Ann").isFailure)
        assertTrue(repo.renamePerson("p1", "Ann").isFailure)
    }

    @Test
    fun `cancellation is propagated and not turned into a failure`() {
        val (repo, _) = repo { _, _ -> throw CancellationException("cancelled") }
        try {
            runBlocking { repo.getFaces("a1") }
            fail("cancellation must not be captured")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
    }
}
