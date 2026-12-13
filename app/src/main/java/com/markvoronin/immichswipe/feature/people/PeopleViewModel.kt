package com.markvoronin.immichswipe.feature.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markvoronin.immichswipe.data.api.missingPermission
import com.markvoronin.immichswipe.data.repository.PeopleRepository
import com.markvoronin.immichswipe.domain.model.AssetFace
import com.markvoronin.immichswipe.domain.model.Person
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

/** A rectangle as fractions (0 to 1) of the picture it is drawn on. */
data class NormBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Why a request failed. [missingPermission] is set when the API key lacks a permission the server named. */
data class PeopleError(val missingPermission: String? = null)

data class PeopleUiState(
    val assetId: String? = null,
    // The faces are being read.
    val isLoading: Boolean = true,
    // The list of people to pick from is being read; it can take several pages, so the faces don't wait for it.
    val isLoadingPeople: Boolean = true,
    // A change is being saved.
    val isBusy: Boolean = false,
    val faces: List<AssetFace> = emptyList(),
    val people: List<Person> = emptyList(),
    val selectedFaceId: String? = null,
    val error: PeopleError? = null
) {
    val selectedFace: AssetFace? get() = faces.firstOrNull { it.id == selectedFaceId }
}

/** Lets the user see the faces Immich found on one asset, and give them to people, rename people, or add and remove faces. */
@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val repository: PeopleRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PeopleUiState())
    val uiState: StateFlow<PeopleUiState> = _uiState.asStateFlow()

    /** Starts over on [assetId]: its faces and the list of people to pick from. */
    fun load(assetId: String) {
        _uiState.value = PeopleUiState(assetId = assetId)
        viewModelScope.launch {
            // Both at once, and the faces shown as soon as they are in.
            val people = async { repository.getAllPeople() }
            val faces = repository.getFaces(assetId)
            _uiState.update { state ->
                if (state.assetId != assetId) return@update state
                state.copy(
                    isLoading = false,
                    faces = faces.getOrDefault(emptyList()),
                    error = state.error ?: faces.exceptionOrNull()?.toPeopleError()
                )
            }
            val loadedPeople = people.await()
            _uiState.update { state ->
                // A change that reloaded the people in the meantime has the newer list.
                if (state.assetId != assetId || !state.isLoadingPeople) return@update state
                state.copy(
                    isLoadingPeople = false,
                    people = loadedPeople.getOrDefault(emptyList()).sortedForPicker(),
                    error = state.error ?: loadedPeople.exceptionOrNull()?.toPeopleError()
                )
            }
        }
    }

    fun selectFace(faceId: String?) {
        _uiState.update { it.copy(selectedFaceId = faceId) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun assignFace(faceId: String, person: Person) =
        change { repository.assignFace(faceId, person.id) }

    fun assignFaceToNewPerson(faceId: String, name: String) = change(reloadPeople = true) {
        repository.createPerson(name).andThen { repository.assignFace(faceId, it.id) }
    }

    fun renamePerson(personId: String, name: String) = change(reloadPeople = true) {
        repository.renamePerson(personId, name)
    }

    /** Removes the face. Immich remembers that, so it is not found again when the photo is rescanned. */
    fun deleteFace(faceId: String) = change { repository.deleteFace(faceId) }

    /** Adds a face drawn by hand. [imageWidth] x [imageHeight] is the pixel space the server gets the box in. */
    fun addFace(personId: String, box: NormBox, imageWidth: Int, imageHeight: Int) = change {
        createFace(personId, box, imageWidth, imageHeight)
    }

    fun addFaceForNewPerson(name: String, box: NormBox, imageWidth: Int, imageHeight: Int) =
        change(reloadPeople = true) {
            repository.createPerson(name).andThen { createFace(it.id, box, imageWidth, imageHeight) }
        }

    private suspend fun createFace(personId: String, box: NormBox, imageWidth: Int, imageHeight: Int): Result<Unit> {
        val assetId = _uiState.value.assetId ?: return Result.failure(IllegalStateException("No asset"))
        return repository.createFace(
            assetId = assetId,
            personId = personId,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            x = (box.left * imageWidth).roundToInt(),
            y = (box.top * imageHeight).roundToInt(),
            width = ((box.right - box.left) * imageWidth).roundToInt().coerceAtLeast(1),
            height = ((box.bottom - box.top) * imageHeight).roundToInt().coerceAtLeast(1)
        )
    }

    /** Runs a change, then reads the faces (and the people, if [reloadPeople]) back so the screen shows what the server has. */
    private fun change(reloadPeople: Boolean = false, action: suspend () -> Result<Unit>) {
        val assetId = _uiState.value.assetId ?: return
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            val result = action()
            val faces = if (result.isSuccess) repository.getFaces(assetId).getOrNull() else null
            val people = if (result.isSuccess && reloadPeople) repository.getAllPeople().getOrNull() else null
            _uiState.update { state ->
                if (state.assetId != assetId) return@update state
                val shownFaces = faces ?: state.faces
                state.copy(
                    isBusy = false,
                    faces = shownFaces,
                    people = people?.sortedForPicker() ?: state.people,
                    isLoadingPeople = state.isLoadingPeople && people == null,
                    selectedFaceId = state.selectedFaceId?.takeIf { id -> shownFaces.any { it.id == id } },
                    error = result.exceptionOrNull()?.toPeopleError()
                )
            }
        }
    }

    private suspend fun <T> Result<T>.andThen(next: suspend (T) -> Result<Unit>): Result<Unit> =
        fold(onSuccess = { next(it) }, onFailure = { Result.failure(it) })

    private fun Throwable.toPeopleError() = PeopleError(missingPermission())

    // Named people first, A to Z; the unnamed ones, which Immich finds by the hundred, last.
    private fun List<Person>.sortedForPicker(): List<Person> =
        sortedWith(compareBy<Person> { it.name.isNullOrBlank() }.thenBy { it.name.orEmpty().lowercase() })
}
