package com.markvoronin.immichswipe.data.api

import com.markvoronin.immichswipe.domain.model.Album
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.model.AssetFace
import com.markvoronin.immichswipe.domain.model.Person
import com.markvoronin.immichswipe.domain.model.ServerVersion
import com.markvoronin.immichswipe.domain.model.User
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ImmichApi {

    @GET("api/users/me")
    suspend fun getCurrentUser(): User

    @GET("api/server/version")
    suspend fun getServerVersion(): ServerVersion

    @GET("api/api-keys/me")
    suspend fun getCurrentApiKey(): ApiKeyResponse

    @GET("api/albums")
    suspend fun getAlbums(): List<Album>

    @GET("api/albums")
    suspend fun getAlbumsForAsset(@Query("assetId") assetId: String): List<Album>

    @GET("api/albums/{id}")
    suspend fun getAlbumDetail(@Path("id") albumId: String): AlbumDetailResponse

    @POST("api/albums")
    suspend fun createAlbum(
        @Body request: CreateAlbumRequest
    ): Album

    /** Deletes the album itself. Its photos stay in the library. */
    @DELETE("api/albums/{id}")
    suspend fun deleteAlbum(@Path("id") albumId: String): Response<Unit>

    @PUT("api/albums/{id}/assets")
    suspend fun addAssetsToAlbum(
        @Path("id") albumId: String,
        @Body request: AddAssetsToAlbumRequest
    ): Response<Unit>

    @HTTP(method = "DELETE", path = "api/albums/{id}/assets", hasBody = true)
    suspend fun removeAssetsFromAlbum(
        @Path("id") albumId: String,
        @Body request: AddAssetsToAlbumRequest
    ): Response<Unit>

    @GET("api/duplicates")
    suspend fun getDuplicates(): List<DuplicateCluster>


    @POST("api/search/metadata")
    suspend fun searchAssets(@Body request: SearchAssetsRequest): SearchResponse

    @POST("api/search/statistics")
    suspend fun getSearchStatistics(@Body request: SearchAssetsRequest): SearchStatisticsResponse

    /**
     * How many photos [userId] owns in an album, split by month. Without an album, it covers the signed-in user's own
     * library. Without [visibility], archived photos count too.
     */
    @GET("api/timeline/buckets")
    suspend fun getTimeBuckets(
        @Query("albumId") albumId: String? = null,
        @Query("userId") userId: String? = null,
        @Query("visibility") visibility: String? = null
    ): List<TimeBucket>

    @GET("api/assets/{id}")
    suspend fun getAssetDetail(@Path("id") assetId: String): Asset


    @HTTP(method = "DELETE", path = "api/assets", hasBody = true)
    suspend fun deleteAssets(@Body request: DeleteAssetsRequest)

    @PUT("api/assets")
    suspend fun updateAssets(@Body request: UpdateAssetsRequest)

    @PUT("api/assets/{id}")
    suspend fun updateAsset(
        @Path("id") assetId: String,
        @Body request: UpdateAssetRequest
    )

    @GET("api/assets/{id}/edits")
    suspend fun getAssetEdits(@Path("id") assetId: String): AssetEditsResponse

    /** Replaces all edits. The list must hold at least one edit; use [removeAssetEdits] to clear them. */
    @PUT("api/assets/{id}/edits")
    suspend fun editAsset(
        @Path("id") assetId: String,
        @Body request: EditAssetRequest
    )

    @DELETE("api/assets/{id}/edits")
    suspend fun removeAssetEdits(@Path("id") assetId: String)

    @GET("api/faces")
    suspend fun getFaces(@Query("id") assetId: String): List<AssetFace>

    @POST("api/faces")
    suspend fun createFace(@Body request: CreateFaceRequest): Response<Unit>

    // Despite the URL, the path holds the PERSON's id and the body holds the FACE's id: that is what the
    // server reads, and what Immich's own web app sends.
    @PUT("api/faces/{personId}")
    suspend fun reassignFace(
        @Path("personId") personId: String,
        @Body request: ReassignFaceRequest
    ): Response<Unit>

    // force = false hides the face for good: it is not detected again when the faces are rescanned.
    @HTTP(method = "DELETE", path = "api/faces/{id}", hasBody = true)
    suspend fun deleteFace(
        @Path("id") faceId: String,
        @Body request: DeleteFaceRequest
    ): Response<Unit>

    @GET("api/people")
    suspend fun getPeople(
        @Query("withHidden") withHidden: Boolean = false,
        @Query("page") page: Int = 1,
        @Query("size") size: Int = 500
    ): PeopleResponse

    @POST("api/people")
    suspend fun createPerson(@Body request: PersonRequest): Person

    @PUT("api/people/{id}")
    suspend fun updatePerson(
        @Path("id") personId: String,
        @Body request: PersonRequest
    ): Person
}


data class EditAssetRequest(
    val edits: List<AssetEditActionItem>
)

data class AssetEditsResponse(
    val assetId: String? = null,
    val edits: List<AssetEditActionItem>? = null
)

data class AssetEditActionItem(
    val action: AssetEditAction,
    val parameters: Map<String, Any>
)

enum class AssetEditAction {
    crop, rotate, mirror,
}


data class UpdateAssetRequest(
    val description: String
)


data class ApiKeyResponse(
    val permissions: List<String>? = null
)


data class UpdateAssetsRequest(
    val ids: List<String>,
    val isFavorite: Boolean? = null,
    val visibility: String? = null, // archive, timeline, hidden, locked
    val rotation: Int? = null,
    val rating: Int? = null // 1 to 5 stars
)


data class DeleteAssetsRequest(
    val ids: List<String>,
    val force: Boolean = false
)


data class SearchAssetsRequest(
    val albumIds: List<String>? = null,
    val ids: List<String>? = null,
    val isNotInAlbum: Boolean? = null,
    val size: Int = 500,
    val page: Int = 1,
    val visibility: String? = null, // archive, timeline, hidden, locked
    val type: String? = null, // IMAGE, VIDEO
    val withExif: Boolean = true,
    val isFavorite: Boolean? = null,
    val order: String? = null // asc, desc, random
)

data class SearchResponse(
    val assets: SearchAssetResult
)

data class TimeBucket(
    val count: Int
)

data class SearchStatisticsResponse(
    val total: Int
)


data class SearchAssetResult(
    val items: List<Asset>,
    val total: Int,
    val nextPage: String? = null
)


data class DuplicateCluster(
    val assets: List<Asset>
)


data class AddAssetsToAlbumRequest(
    val ids: List<String>
)

/** A face drawn by hand. x, y, width and height are in the imageWidth x imageHeight pixel space. */
data class CreateFaceRequest(
    val assetId: String,
    val personId: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

/** [id] is the face to give to the person named in the URL. */
data class ReassignFaceRequest(val id: String)

data class DeleteFaceRequest(val force: Boolean = false)

data class PeopleResponse(
    val people: List<Person>? = null,
    val hasNextPage: Boolean? = null
)

data class PersonRequest(val name: String)

data class CreateAlbumRequest(
    val albumName: String,
    val description: String? = null,
    val assetIds: List<String>? = null
)

data class AlbumDetailResponse(
    val id: String,
    val albumName: String,
    val description: String? = null,
    val assetCount: Int = 0,
    val albumThumbnailAssetId: String? = null,
    val assets: List<Asset> = emptyList()
)