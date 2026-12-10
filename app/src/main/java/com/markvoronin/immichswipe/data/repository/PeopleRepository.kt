package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.core.util.runCatchingCancellable
import com.markvoronin.immichswipe.data.api.CreateFaceRequest
import com.markvoronin.immichswipe.data.api.DeleteFaceRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.PersonRequest
import com.markvoronin.immichswipe.data.api.ReassignFaceRequest
import com.markvoronin.immichswipe.domain.model.AssetFace
import com.markvoronin.immichswipe.domain.model.Person
import retrofit2.HttpException
import retrofit2.Response

// Provided by RepositoryModule (the constructor has an optional parameter Dagger cannot satisfy).
class PeopleRepository(
    private val sessionManager: SessionManager,
    private val customApi: ImmichApi? = null
) {
    private val api: ImmichApi
        get() = customApi ?: sessionManager.api ?: error("No active API session")

    suspend fun getFaces(assetId: String): Result<List<AssetFace>> =
        runCatchingCancellable { api.getFaces(assetId) }
            .onFailure { AppLogger.e("PeopleRepository", "Error loading the faces of $assetId", it) }

    /** Every person, page by page, so a big library is not cut off. */
    suspend fun getAllPeople(): Result<List<Person>> =
        runCatchingCancellable {
            val people = mutableListOf<Person>()
            var page = 1
            do {
                val response = api.getPeople(page = page)
                people += response.people.orEmpty()
                page++
            } while (response.hasNextPage == true && !response.people.isNullOrEmpty())
            people.toList()
        }.onFailure { AppLogger.e("PeopleRepository", "Error loading the people", it) }

    suspend fun createPerson(name: String): Result<Person> =
        runCatchingCancellable { api.createPerson(PersonRequest(name.trim())) }
            .onFailure { AppLogger.e("PeopleRepository", "Error creating a person", it) }

    suspend fun renamePerson(personId: String, name: String): Result<Unit> =
        runCatchingCancellable { api.updatePerson(personId, PersonRequest(name.trim())) }
            .map { }
            .onFailure { AppLogger.e("PeopleRepository", "Error renaming person $personId", it) }

    suspend fun assignFace(faceId: String, personId: String): Result<Unit> =
        runCatchingCancellable { api.reassignFace(personId, ReassignFaceRequest(faceId)).requireSuccess() }
            .onFailure { AppLogger.e("PeopleRepository", "Error giving face $faceId to person $personId", it) }

    suspend fun deleteFace(faceId: String): Result<Unit> =
        runCatchingCancellable { api.deleteFace(faceId, DeleteFaceRequest(force = false)).requireSuccess() }
            .onFailure { AppLogger.e("PeopleRepository", "Error removing face $faceId", it) }

    suspend fun createFace(
        assetId: String,
        personId: String,
        imageWidth: Int,
        imageHeight: Int,
        x: Int,
        y: Int,
        width: Int,
        height: Int
    ): Result<Unit> =
        runCatchingCancellable {
            api.createFace(CreateFaceRequest(assetId, personId, imageWidth, imageHeight, x, y, width, height))
                .requireSuccess()
        }.onFailure { AppLogger.e("PeopleRepository", "Error adding a face to $assetId", it) }

    private fun Response<Unit>.requireSuccess() {
        if (!isSuccessful) throw HttpException(this)
    }
}
