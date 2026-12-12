package com.markvoronin.immichswipe.feature.people

import com.markvoronin.immichswipe.data.repository.PeopleRepository
import com.markvoronin.immichswipe.domain.model.AssetFace
import com.markvoronin.immichswipe.domain.model.Person
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PeopleViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private val ann = Person("p1", "Ann")
    private val bob = Person("p2", "Bob")
    private val unnamed = Person("p3", "")

    // A 1000 x 500 picture, so a box's pixels are easy to check by eye.
    private fun face(id: String, person: Person? = null) = AssetFace(id, 1000, 500, 100, 50, 300, 250, person)

    private val repository = mockk<PeopleRepository>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun refusedFor(permission: String) = HttpException(
        Response.error<Unit>(403, """{"message":"Missing required permission: $permission"}""".toResponseBody())
    )

    private fun loaded(
        faces: List<AssetFace> = listOf(face("f1", ann)),
        people: List<Person> = listOf(bob, unnamed, ann)
    ): PeopleViewModel {
        coEvery { repository.getFaces("a1") } returns Result.success(faces)
        coEvery { repository.getAllPeople() } returns Result.success(people)
        return PeopleViewModel(repository).also { it.load("a1") }
    }

    @Test
    fun `loading shows the faces and the people, named ones first`() {
        val vm = loaded()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals("a1", state.assetId)
        assertEquals(listOf("f1"), state.faces.map { it.id })
        assertEquals(listOf(ann, bob, unnamed), state.people)
        assertNull(state.error)
    }

    @Test
    fun `a refused load names the missing permission and still shows what it could read`() {
        coEvery { repository.getFaces("a1") } returns Result.failure(refusedFor("face.read"))
        coEvery { repository.getAllPeople() } returns Result.success(listOf(ann))
        val vm = PeopleViewModel(repository)

        vm.load("a1")

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.faces.isEmpty())
        assertEquals(listOf(ann), state.people)
        assertEquals(PeopleError(missingPermission = "face.read"), state.error)
    }

    @Test
    fun `the faces show while the people are still loading`() {
        val people = CompletableDeferred<Result<List<Person>>>()
        coEvery { repository.getFaces("a1") } returns Result.success(listOf(face("f1", ann)))
        coEvery { repository.getAllPeople() } coAnswers { people.await() }
        val vm = PeopleViewModel(repository)

        vm.load("a1")

        assertFalse(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.isLoadingPeople)
        assertEquals(listOf("f1"), vm.uiState.value.faces.map { it.id })

        people.complete(Result.success(listOf(bob, ann)))

        assertFalse(vm.uiState.value.isLoadingPeople)
        assertEquals(listOf(ann, bob), vm.uiState.value.people)
    }

    @Test
    fun `people reloaded by a change are not overwritten by the first load`() {
        val cat = Person("p9", "Cat")
        val firstLoad = CompletableDeferred<Result<List<Person>>>()
        coEvery { repository.getFaces("a1") } returns Result.success(listOf(face("f1")))
        coEvery { repository.getAllPeople() } coAnswers { firstLoad.await() }
        val vm = PeopleViewModel(repository)
        vm.load("a1")

        coEvery { repository.createPerson("Cat") } returns Result.success(cat)
        coEvery { repository.assignFace("f1", "p9") } returns Result.success(Unit)
        coEvery { repository.getAllPeople() } returns Result.success(listOf(ann, cat))
        vm.assignFaceToNewPerson("f1", "Cat")
        firstLoad.complete(Result.success(listOf(ann)))

        assertEquals(listOf(ann, cat), vm.uiState.value.people)
        assertFalse(vm.uiState.value.isLoadingPeople)
    }

    @Test
    fun `a failed load for another reason names no permission`() {
        coEvery { repository.getFaces("a1") } returns Result.failure(IOException("offline"))
        coEvery { repository.getAllPeople() } returns Result.failure(IOException("offline"))
        val vm = PeopleViewModel(repository)

        vm.load("a1")

        assertEquals(PeopleError(missingPermission = null), vm.uiState.value.error)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun `giving a face to a person reads the faces back`() {
        val vm = loaded()
        coEvery { repository.assignFace("f1", "p2") } returns Result.success(Unit)
        coEvery { repository.getFaces("a1") } returns Result.success(listOf(face("f1", bob)))
        vm.selectFace("f1")

        vm.assignFace("f1", bob)

        assertEquals(bob, vm.uiState.value.faces.single().person)
        assertEquals("f1", vm.uiState.value.selectedFaceId)
        assertFalse(vm.uiState.value.isBusy)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `a face can be given to a new person`() {
        val cat = Person("p9", "Cat")
        val vm = loaded()
        coEvery { repository.createPerson("Cat") } returns Result.success(cat)
        coEvery { repository.assignFace("f1", "p9") } returns Result.success(Unit)
        coEvery { repository.getFaces("a1") } returns Result.success(listOf(face("f1", cat)))
        coEvery { repository.getAllPeople() } returns Result.success(listOf(ann, bob, cat))

        vm.assignFaceToNewPerson("f1", "Cat")

        assertEquals(cat, vm.uiState.value.faces.single().person)
        assertEquals(listOf(ann, bob, cat), vm.uiState.value.people)
    }

    @Test
    fun `a person that could not be created is not given the face`() {
        val vm = loaded()
        coEvery { repository.createPerson("Cat") } returns Result.failure(refusedFor("person.create"))

        vm.assignFaceToNewPerson("f1", "Cat")

        coVerify(exactly = 0) { repository.assignFace(any(), any()) }
        assertEquals(PeopleError(missingPermission = "person.create"), vm.uiState.value.error)
        assertFalse(vm.uiState.value.isBusy)
    }

    @Test
    fun `a refused change keeps the faces and can be dismissed`() {
        val vm = loaded()
        coEvery { repository.assignFace("f1", "p2") } returns Result.failure(refusedFor("face.update"))

        vm.assignFace("f1", bob)

        assertEquals(ann, vm.uiState.value.faces.single().person)
        assertEquals(PeopleError(missingPermission = "face.update"), vm.uiState.value.error)

        vm.clearError()
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `removing a face clears the selection`() {
        val vm = loaded()
        coEvery { repository.deleteFace("f1") } returns Result.success(Unit)
        coEvery { repository.getFaces("a1") } returns Result.success(emptyList())
        vm.selectFace("f1")

        vm.deleteFace("f1")

        assertTrue(vm.uiState.value.faces.isEmpty())
        assertNull(vm.uiState.value.selectedFaceId)
    }

    @Test
    fun `renaming a person reloads the faces and the people`() {
        val vm = loaded()
        val anna = Person("p1", "Anna")
        coEvery { repository.renamePerson("p1", "Anna") } returns Result.success(Unit)
        coEvery { repository.getFaces("a1") } returns Result.success(listOf(face("f1", anna)))
        coEvery { repository.getAllPeople() } returns Result.success(listOf(anna, bob))

        vm.renamePerson("p1", "Anna")

        assertEquals(anna, vm.uiState.value.faces.single().person)
        assertEquals(listOf(anna, bob), vm.uiState.value.people)
    }

    @Test
    fun `a drawn face is sent in pixels of the faces' picture`() {
        val vm = loaded()
        coEvery { repository.createFace("a1", "p1", 1000, 500, 100, 100, 200, 200) } returns Result.success(Unit)

        vm.addFace("p1", NormBox(left = 0.1f, top = 0.2f, right = 0.3f, bottom = 0.6f), 1000, 500)

        coVerify { repository.createFace("a1", "p1", 1000, 500, 100, 100, 200, 200) }
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `a drawn face for a new person creates the person first`() {
        val cat = Person("p9", "Cat")
        val vm = loaded()
        coEvery { repository.createPerson("Cat") } returns Result.success(cat)
        coEvery { repository.createFace("a1", "p9", 1000, 500, 100, 100, 200, 200) } returns Result.success(Unit)

        vm.addFaceForNewPerson("Cat", NormBox(0.1f, 0.2f, 0.3f, 0.6f), 1000, 500)

        coVerify { repository.createPerson("Cat") }
        coVerify { repository.createFace("a1", "p9", 1000, 500, 100, 100, 200, 200) }
    }

    @Test
    fun `a box that rounds to nothing is still at least one pixel`() {
        val vm = loaded()
        coEvery { repository.createFace("a1", "p1", 1000, 500, 100, 100, 1, 1) } returns Result.success(Unit)

        vm.addFace("p1", NormBox(0.1f, 0.2f, 0.1f, 0.2f), 1000, 500)

        coVerify { repository.createFace("a1", "p1", 1000, 500, 100, 100, 1, 1) }
    }

    @Test
    fun `loading another asset starts over`() {
        val vm = loaded()
        vm.selectFace("f1")
        coEvery { repository.getFaces("a2") } returns Result.success(emptyList())

        vm.load("a2")

        val state = vm.uiState.value
        assertEquals("a2", state.assetId)
        assertTrue(state.faces.isEmpty())
        assertNull(state.selectedFaceId)
    }
}
