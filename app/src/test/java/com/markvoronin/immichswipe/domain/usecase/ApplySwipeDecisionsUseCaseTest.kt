package com.markvoronin.immichswipe.domain.usecase

import com.markvoronin.immichswipe.core.SessionManager
import com.markvoronin.immichswipe.data.api.AssetEditsResponse
import com.markvoronin.immichswipe.data.api.DeleteAssetsRequest
import com.markvoronin.immichswipe.data.api.EditAssetRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.api.UpdateAssetsRequest
import com.markvoronin.immichswipe.data.local.dao.AlbumAssetDao
import com.markvoronin.immichswipe.data.local.dao.SwipeDecisionDao
import com.markvoronin.immichswipe.data.local.entity.AlbumAssetEntity
import com.markvoronin.immichswipe.data.local.entity.SyncHistoryEntity
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.OtherOwners
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.usecase.ApplySwipeDecisionsUseCase.SyncStep
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import com.markvoronin.immichswipe.testutil.FakeOtherOwners
import com.markvoronin.immichswipe.testutil.RecordedCall
import com.markvoronin.immichswipe.testutil.fake
import com.markvoronin.immichswipe.testutil.testSessionManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/**
 * Exercises the use case against fake server and database layers, focusing on what happens when a
 * server step fails: the affected items must stay pending and must not be reported as done.
 */
class ApplySwipeDecisionsUseCaseTest {

    private class Env(
        failingApi: Set<String> = emptySet(),
        failingDecisionDao: Set<String> = emptySet(),
        apiError: (String) -> Exception = { RuntimeException("$it failed") },
        /** Photos of the account "other", which has its own API. */
        private val othersPhotos: Set<String> = emptySet(),
        failingOtherApi: Set<String> = emptySet()
    ) {
        val otherApi = mutableListOf<RecordedCall>()
        val api = mutableListOf<RecordedCall>()
        val decisionDao = mutableListOf<RecordedCall>()
        val albumAssetDao = mutableListOf<RecordedCall>()

        /** What the database reports as not yet synced; the tests set it before applying. */
        var unsyncedIds: List<String> = emptyList()

        val useCase: ApplySwipeDecisionsUseCase

        init {
            val fakeApi = fake<ImmichApi>(api) { name, _ ->
                when (name) {
                    in failingApi -> throw apiError(name)
                    "getAssetEdits" -> AssetEditsResponse(edits = emptyList())
                    else -> Unit
                }
            }
            val fakeOtherApi = fake<ImmichApi>(otherApi) { name, _ ->
                when (name) {
                    in failingOtherApi -> throw apiError(name)
                    "getAssetEdits" -> AssetEditsResponse(edits = emptyList())
                    else -> Unit
                }
            }
            val hasOthers = othersPhotos.isNotEmpty()
            val sessionManager = if (hasOthers) mockk<SessionManager> { every { getUserId() } returns "u" } else testSessionManager()
            val dao = fake<AlbumAssetDao>(albumAssetDao) { name, args ->
                if (name != "getAssetsByIds") Unit
                else (args[1] as List<*>).map {
                    AlbumAssetEntity("album", it as String, "u", ownerId = if (it in othersPhotos) "other" else "u")
                }
            }
            val owners = if (hasOthers) FakeOtherOwners(mapOf("other" to "Bea"), mapOf("other" to fakeOtherApi)) else OtherOwners.None
            val assets = AssetRepository(sessionManager, fakeApi, dao, owners)
            val decisions = SwipeDecisionRepository(fake<SwipeDecisionDao>(decisionDao) { name, _ ->
                when (name) {
                    in failingDecisionDao -> throw RuntimeException("$name failed")
                    "getUnsyncedAssetIds" -> unsyncedIds
                    else -> Unit
                }
            })
            useCase = ApplySwipeDecisionsUseCase(assets, decisions)
        }

        fun apiCalls(name: String) = api.filter { it.name == name }
        fun daoCalls(name: String) = decisionDao.filter { it.name == name }

        /** The rotation last stored locally for each asset. */
        fun storedRotations() = albumAssetDao.filter { it.name == "updateRotation" }
            .associate { it.args[0] as String to it.args[2] as Int }
    }

    private fun asset(id: String) = Asset(id = id, ownerId = "u", fileCreatedAt = "", type = "IMAGE")

    private fun apply(
        env: Env,
        decisions: Map<String, SwipeDecision>,
        favorites: Map<String, Boolean> = emptyMap(),
        rotations: Map<String, Int> = emptyMap(),
        assets: List<Asset> = decisions.keys.map(::asset),
        unsyncedIds: List<String> = decisions.keys.toList()
    ) = runBlocking {
        env.unsyncedIds = unsyncedIds
        env.useCase(
            userId = "u",
            currentAssets = assets,
            decisions = decisions,
            localRotations = rotations,
            localFavorites = favorites,
            deletedCount = decisions.values.count { it == SwipeDecision.DELETE },
            deletedSize = 1000L,
            lockedCount = decisions.values.count { it == SwipeDecision.LOCK }
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun Env.syncedIds() = daoCalls("markAsSynced").flatMap { it.args[0] as List<String> }

    private fun Env.history(): SyncHistoryEntity = daoCalls("insertSyncHistory").single().args[0] as SyncHistoryEntity

    private val mixed = mapOf(
        "del" to SwipeDecision.DELETE,
        "arc" to SwipeDecision.ARCHIVE,
        "keep" to SwipeDecision.KEEP
    )

    @Test
    fun `everything succeeds`() {
        val env = Env()
        val result = apply(env, mixed)

        assertFalse(result.hasFailures)
        assertEquals(listOf("del"), result.toDelete)
        assertEquals(listOf("del"), result.deletedAssets.map { it.id })
        assertEquals(1, env.apiCalls("deleteAssets").size)
        assertEquals(1, env.apiCalls("updateAssets").size)
        // Deleted assets are removed locally; archived and kept ones are marked synced.
        assertEquals(setOf("arc", "keep"), env.syncedIds().toSet())
        // Each with the decision that was sent, so one that was changed meanwhile stays pending.
        assertEquals(
            setOf(listOf("arc") to "ARCHIVE", listOf("keep") to "KEEP"),
            env.daoCalls("markAsSynced").map { it.args[0] to it.args[2] }.toSet()
        )
        val history = env.history()
        assertEquals(1, history.deletedCount)
        assertEquals(1, history.archivedCount)
        assertEquals(1, history.keptCount)
    }

    @Test
    fun `failed delete stays pending and is not counted`() {
        val env = Env(failingApi = setOf("deleteAssets"))
        val result = apply(env, mapOf("del" to SwipeDecision.DELETE, "keep" to SwipeDecision.KEEP))

        assertEquals(setOf(SyncStep.DELETE), result.failedSteps)
        assertTrue(result.hasFailures)
        // The asset is not reported as deleted, so the screen keeps it and its decision.
        assertTrue(result.toDelete.isEmpty())
        assertTrue(result.deletedAssets.isEmpty())
        assertTrue(env.daoCalls("deleteDecisions").isEmpty())
        assertFalse("del" in env.syncedIds())
        // Nothing was applied, and kept items are deferred, so no history row is written.
        assertTrue(env.daoCalls("insertSyncHistory").isEmpty())
    }

    @Test
    fun `a 403 from the server is reported as a missing permission`() {
        val env = Env(
            failingApi = setOf("deleteAssets"),
            apiError = { HttpException(Response.error<Unit>(403, "".toResponseBody())) }
        )
        val result = apply(env, mapOf("del" to SwipeDecision.DELETE))

        assertTrue(result.permissionDenied)
        assertTrue(result.hasFailures)
    }

    @Test
    fun `other failures are not reported as a missing permission`() {
        val rejected = Env(
            failingApi = setOf("deleteAssets"),
            apiError = { HttpException(Response.error<Unit>(400, "".toResponseBody())) }
        )
        assertFalse(apply(rejected, mapOf("del" to SwipeDecision.DELETE)).permissionDenied)

        val offline = Env(failingApi = setOf("deleteAssets"))
        assertFalse(apply(offline, mapOf("del" to SwipeDecision.DELETE)).permissionDenied)
    }

    @Test
    fun `a failing step does not stop the others`() {
        val env = Env(failingApi = setOf("deleteAssets"))
        val result = apply(env, mixed)

        assertEquals(setOf(SyncStep.DELETE), result.failedSteps)
        assertEquals("archive still runs", 1, env.apiCalls("updateAssets").size)
        assertTrue("arc" in env.syncedIds())
        // Archive succeeded so it is recorded, but delete and kept are not.
        val history = env.history()
        assertEquals(0, history.deletedCount)
        assertEquals(0, history.keptCount)
        assertEquals(1, history.archivedCount)
    }

    @Test
    fun `failed archive is not marked synced`() {
        val env = Env(failingApi = setOf("updateAssets"))
        val result = apply(env, mixed)

        assertTrue(SyncStep.ARCHIVE in result.failedSteps)
        assertFalse("arc" in env.syncedIds())
        assertFalse("keep" in env.syncedIds())
        // Deleted fine, so it is recorded; kept stays pending so the retry counts it.
        val history = env.history()
        assertEquals(1, history.deletedCount)
        assertEquals(0, history.archivedCount)
        assertEquals(0, history.keptCount)
    }

    @Test
    fun `already synced keep and archive decisions are neither sent nor counted again`() {
        val env = Env()
        val decisions = mapOf(
            "arcOld" to SwipeDecision.ARCHIVE,
            "keepOld" to SwipeDecision.KEEP,
            "arcNew" to SwipeDecision.ARCHIVE,
            "keepNew" to SwipeDecision.KEEP,
            "del" to SwipeDecision.DELETE
        )
        apply(env, decisions, unsyncedIds = listOf("arcNew", "keepNew", "del"))

        val archived = (env.apiCalls("updateAssets").single().args[0] as UpdateAssetsRequest).ids
        assertEquals(listOf("arcNew"), archived)
        val history = env.history()
        assertEquals(1, history.archivedCount)
        assertEquals(1, history.keptCount)
        assertEquals(1, history.deletedCount)
    }

    @Test
    fun `a sync with nothing pending writes no history`() {
        val env = Env()
        apply(env, mapOf("arcOld" to SwipeDecision.ARCHIVE, "keepOld" to SwipeDecision.KEEP), unsyncedIds = emptyList())

        assertTrue(env.apiCalls("updateAssets").isEmpty())
        assertTrue(env.daoCalls("insertSyncHistory").isEmpty())
    }

    @Test
    fun `failed favorites are returned so they can be retried`() {
        val env = Env(failingApi = setOf("updateAssets"))
        val result = apply(env, mapOf("keep" to SwipeDecision.KEEP), favorites = mapOf("f1" to true, "f2" to false))

        assertTrue(SyncStep.FAVORITES in result.failedSteps)
        assertEquals(setOf("f1", "f2"), result.failedFavoriteIds)
    }

    @Test
    fun `sent favorites are no longer pending`() {
        val env = Env()
        apply(env, emptyMap(), favorites = mapOf("on" to true, "off" to false))

        assertEquals(
            setOf(listOf("on") to true, listOf("off") to false),
            env.daoCalls("deleteSyncedFavorites").map { it.args[0] to it.args[2] }.toSet()
        )
    }

    @Test
    fun `failed favorites stay pending`() {
        val env = Env(failingApi = setOf("updateAssets"))
        apply(env, emptyMap(), favorites = mapOf("on" to true))

        assertTrue(env.daoCalls("deleteSyncedFavorites").isEmpty())
    }

    @Test
    fun `a photo is favorited before it is locked`() {
        val env = Env()
        apply(env, mapOf("a" to SwipeDecision.LOCK), favorites = mapOf("a" to true))

        val requests = env.apiCalls("updateAssets").map { it.args[0] as UpdateAssetsRequest }
        assertEquals(listOf(true, null), requests.map { it.isFavorite })
        assertEquals("locked", requests.last().visibility)
    }

    @Test
    fun `the favorite of a deleted photo is dropped instead of sent`() {
        val env = Env()
        val result = apply(env, mapOf("a" to SwipeDecision.DELETE), favorites = mapOf("a" to true))

        assertTrue(env.apiCalls("updateAssets").isEmpty())
        assertEquals(listOf("a"), env.daoCalls("deletePendingFavorites").single().args[0])
        assertTrue(result.failedFavoriteIds.isEmpty())
    }

    @Test
    fun `the favorite of a photo that could not be deleted keeps waiting`() {
        val env = Env(failingApi = setOf("deleteAssets"))
        val result = apply(env, mapOf("a" to SwipeDecision.DELETE), favorites = mapOf("a" to true))

        assertEquals(setOf("a"), result.failedFavoriteIds)
        assertTrue(env.daoCalls("deletePendingFavorites").isEmpty())
    }

    @Test
    fun `successful favorites are not reported as failed`() {
        val env = Env()
        val result = apply(env, mapOf("keep" to SwipeDecision.KEEP), favorites = mapOf("f1" to true))

        assertFalse(result.hasFailures)
        assertTrue(result.failedFavoriteIds.isEmpty())
    }

    @Test
    fun `local cleanup failing after a successful server delete is not a sync failure`() {
        val env = Env(failingDecisionDao = setOf("deleteDecisions"))
        val result = apply(env, mapOf("del" to SwipeDecision.DELETE, "keep" to SwipeDecision.KEEP))

        assertFalse(result.hasFailures)
        // The server delete happened, so the asset counts as deleted and is recorded in the history.
        assertEquals(listOf("del"), result.toDelete)
        assertEquals(1, env.apiCalls("deleteAssets").size)
        assertEquals(1, env.history().deletedCount)
    }

    @Test
    fun `a synced rotation is reset locally so the server image is not turned twice`() {
        val env = Env()
        val result = apply(env, mapOf("keep" to SwipeDecision.KEEP), rotations = mapOf("keep" to 90))

        assertFalse(result.hasFailures)
        val sent = env.apiCalls("editAsset").single()
        assertEquals("keep", sent.args[0])
        assertEquals(mapOf("angle" to 90), (sent.args[1] as EditAssetRequest).edits.single().parameters)
        assertEquals(setOf("keep"), result.syncedRotationIds)
        assertEquals(mapOf("keep" to 0), env.storedRotations())
    }

    @Test
    fun `assets being deleted or locked are not rotated`() {
        val env = Env()
        val result = apply(
            env,
            mapOf("del" to SwipeDecision.DELETE, "lock" to SwipeDecision.LOCK),
            rotations = mapOf("del" to 90, "lock" to 180)
        )

        assertTrue(env.apiCalls("getAssetEdits").isEmpty())
        assertTrue(env.apiCalls("editAsset").isEmpty())
        assertTrue(result.syncedRotationIds.isEmpty())
    }

    @Test
    fun `a failed rotation stays pending and is reported for that asset`() {
        val env = Env(failingApi = setOf("editAsset"))
        val result = apply(env, mapOf("keep" to SwipeDecision.KEEP), rotations = mapOf("keep" to 90))

        assertEquals(setOf(SyncStep.ROTATION), result.failedSteps)
        assertEquals(setOf("keep"), result.failedRotationIds)
        assertTrue(result.syncedRotationIds.isEmpty())
        assertEquals(mapOf("keep" to 90), env.storedRotations())
    }

    @Test
    fun `a server without the edits API keeps rotations on the device without a failure`() {
        val env = Env(
            failingApi = setOf("getAssetEdits"),
            apiError = { HttpException(Response.error<Unit>(404, "".toResponseBody())) }
        )
        val result = apply(
            env,
            mapOf("a" to SwipeDecision.KEEP, "b" to SwipeDecision.KEEP),
            rotations = mapOf("a" to 90, "b" to 270)
        )

        assertFalse(result.hasFailures)
        assertTrue(result.syncedRotationIds.isEmpty())
        assertEquals(mapOf("a" to 90, "b" to 270), env.storedRotations())
        assertEquals("stops asking once the server said no", 1, env.apiCalls("getAssetEdits").size)
    }

    @Test
    fun `a rotation turned all the way round sends nothing and is cleared`() {
        val env = Env()
        val result = apply(env, mapOf("keep" to SwipeDecision.KEEP), rotations = mapOf("keep" to 0))

        assertTrue(env.apiCalls("getAssetEdits").isEmpty())
        assertEquals(setOf("keep"), result.syncedRotationIds)
        assertEquals(mapOf("keep" to 0), env.storedRotations())
    }

    private fun List<RecordedCall>.deletedIds() =
        filter { it.name == "deleteAssets" }.flatMap { (it.args[0] as DeleteAssetsRequest).ids }

    private fun List<RecordedCall>.updatedIds() =
        filter { it.name == "updateAssets" }.map { (it.args[0] as UpdateAssetsRequest).ids }

    @Test
    fun `each photo is changed with its owner's key`() {
        val env = Env(othersPhotos = setOf("theirDel", "theirArc", "theirLock", "theirRot"))
        val result = apply(
            env,
            mapOf(
                "del" to SwipeDecision.DELETE, "theirDel" to SwipeDecision.DELETE,
                "arc" to SwipeDecision.ARCHIVE, "theirArc" to SwipeDecision.ARCHIVE,
                "theirLock" to SwipeDecision.LOCK
            ),
            favorites = mapOf("arc" to true, "theirArc" to true),
            rotations = mapOf("theirRot" to 90)
        )

        assertFalse(result.hasFailures)
        assertEquals(listOf("del", "theirDel"), result.toDelete)
        assertEquals(listOf("del"), env.api.deletedIds())
        assertEquals(listOf("theirDel"), env.otherApi.deletedIds())
        // Favorites, then the archive; the lock is only the other account's.
        assertEquals(listOf(listOf("arc"), listOf("arc")), env.api.updatedIds())
        assertEquals(listOf(listOf("theirArc"), listOf("theirArc"), listOf("theirLock")), env.otherApi.updatedIds())
        assertTrue(env.otherApi.any { it.name == "editAsset" })
        assertFalse(env.api.any { it.name == "editAsset" })
    }

    @Test
    fun `a failure on one owner's photos only keeps those pending`() {
        val env = Env(othersPhotos = setOf("theirDel", "theirArc"), failingOtherApi = setOf("deleteAssets"))
        val result = apply(
            env,
            mapOf(
                "del" to SwipeDecision.DELETE, "theirDel" to SwipeDecision.DELETE,
                "theirArc" to SwipeDecision.ARCHIVE, "keep" to SwipeDecision.KEEP
            )
        )

        assertEquals(setOf(SyncStep.DELETE), result.failedSteps)
        assertEquals(listOf("del"), result.toDelete)
        assertEquals(listOf("del"), result.deletedAssets.map { it.id })
        assertEquals(listOf("del"), env.daoCalls("deleteDecisions").flatMap { it.args[0] as List<*> })
        assertEquals(listOf("theirArc"), env.syncedIds())
        assertEquals(1, env.history().deletedCount)
        assertEquals(1, env.history().archivedCount)
    }
}
