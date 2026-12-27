package com.markvoronin.immichswipe.domain.usecase

import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.data.repository.AssetRepository
import com.markvoronin.immichswipe.data.repository.SwipeDecisionRepository
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import javax.inject.Inject

class ApplySwipeDecisionsUseCase @Inject constructor(
    private val assetRepository: AssetRepository,
    private val swipeDecisionRepository: SwipeDecisionRepository
) {
    suspend operator fun invoke(
        userId: String,
        currentAssets: List<Asset>,
        decisions: Map<String, SwipeDecision>,
        localRotations: Map<String, Int>,
        localFavorites: Map<String, Boolean>,
        deletedCount: Int,
        deletedSize: Long,
        lockedCount: Int
    ): ApplyResult = withContext(Dispatchers.IO) {
        // The screen keeps already synced KEEP and ARCHIVE decisions, so only the pending ones are
        // sent and counted; otherwise every sync would count them again.
        val pendingIds = swipeDecisionRepository.getUnsyncedAssetIds(userId).toHashSet()
        val toDelete = decisions.filter { it.value == SwipeDecision.DELETE }.keys.toList()
        val toArchive = decisions.filter { it.value == SwipeDecision.ARCHIVE && it.key in pendingIds }.keys.toList()
        val toLock = decisions.filter { it.value == SwipeDecision.LOCK }.keys.toList()
        val keptCount = decisions.count { it.value == SwipeDecision.KEEP && it.key in pendingIds }
        val allSwipedIds = decisions.keys.toList()
        // The assets leaving the deck. A hash set: membership is checked once per swiped asset, and a
        // list would make that quadratic on big albums.
        val leaving = HashSet<String>(toDelete.size + toLock.size).apply {
            addAll(toDelete)
            addAll(toLock)
        }

        AppLogger.i(
            "ApplySwipeDecisionsUseCase",
            "Applying changes: ${toDelete.size} to delete, $keptCount kept, ${toArchive.size} archive, $lockedCount locked"
        )

        val failedSteps = linkedSetOf<SyncStep>()
        val failedIds = HashSet<String>()
        // Immich answers 403 when the API key lacks the permission a step needs.
        var permissionDenied = false

        // Runs one server step. On failure the step is recorded, the affected ids are flagged so
        // they stay pending, and the remaining steps still run.
        suspend fun step(kind: SyncStep, ids: Collection<String>, block: suspend () -> Unit): Boolean {
            return try {
                block()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("ApplySwipeDecisionsUseCase", "Sync step $kind failed: ${e.message}", e)
                failedSteps += kind
                failedIds += ids
                if ((e as? HttpException)?.code() == 403) permissionDenied = true
                false
            }
        }

        // Local bookkeeping that follows a successful server call. Its failure must not turn the
        // already applied server change into a reported failure (and a pointless retry).
        suspend fun bestEffortLocal(what: String, block: suspend () -> Unit) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w("ApplySwipeDecisionsUseCase", "Local step '$what' failed after the server change was applied: ${e.message}")
            }
        }

        // 0. Send the favorites first: Immich refuses to change a photo once it is locked. The ones on
        // photos being deleted are not sent.
        val failedFavorites = HashSet<String>()
        val deleting = toDelete.toHashSet()
        for (isFavorite in listOf(true, false)) {
            val ids = localFavorites.filter { it.value == isFavorite && it.key !in deleting }.keys.toList()
            if (ids.isEmpty()) continue
            val sent = step(SyncStep.FAVORITES, emptyList()) { assetRepository.updateAssets(ids, isFavorite = isFavorite) }
            if (sent) {
                bestEffortLocal("clear sent favorites") {
                    swipeDecisionRepository.markFavoritesAsSynced(ids, userId, isFavorite)
                }
            } else {
                failedFavorites += ids
            }
        }

        // 1. Delete on server (and local cache via AssetRepository)
        val deleteOk = toDelete.isEmpty() || step(SyncStep.DELETE, toDelete) {
            assetRepository.deleteAssets(toDelete)
            // These decisions are no longer relevant once the assets are gone. The server step already
            // succeeded, so a local failure here is only logged.
            bestEffortLocal("remove delete decisions") { swipeDecisionRepository.removeDecisions(toDelete, userId) }
            bestEffortLocal("remove favorites of deleted assets") {
                swipeDecisionRepository.removePendingFavorites(toDelete, userId)
            }
        }
        // Still there, so their favorites are still waiting too.
        if (!deleteOk) failedFavorites += localFavorites.keys.filter { it in deleting }

        // 1b. Sync archive decisions to Immich server
        val archiveOk = toArchive.isEmpty() || step(SyncStep.ARCHIVE, toArchive) {
            assetRepository.updateAssets(toArchive, visibility = "archive")
        }

        // 1c. Sync lock decisions to Immich server (Immich API expects "locked" for locked/hidden assets)
        val lockOk = toLock.isEmpty() || step(SyncStep.LOCK, toLock) {
            assetRepository.updateAssets(toLock, visibility = "locked")
            bestEffortLocal("clean up locked assets") {
                assetRepository.deleteLocalAssets(toLock)
                swipeDecisionRepository.removeDecisions(toLock, userId)
            }
        }

        // 2. Mark decisions as synced only when their server step succeeded (KEEP, ARCHIVE). Kept items
        // have no server step, so they wait until everything succeeded and are counted by the retry.
        val allServerStepsOk = deleteOk && archiveOk && lockOk
        val toMarkSynced = allSwipedIds.filter {
            it !in leaving && it !in failedIds &&
                (allServerStepsOk || decisions[it] != SwipeDecision.KEEP)
        }
        toMarkSynced.groupBy { decisions.getValue(it) }.forEach { (decision, ids) ->
            swipeDecisionRepository.markAsSynced(ids, userId, decision.name)
        }

        // 2b. Send pending rotations. Assets being deleted or locked are skipped: they leave the deck.
        // Once the server has a rotation its image shows it, so the local one goes back to 0; otherwise
        // the picture would be turned twice.
        val syncedRotations = HashSet<String>()
        val failedRotations = HashSet<String>()
        var editsSupported = true
        localRotations.forEach { (assetId, rot) ->
            if (assetId in leaving) return@forEach
            if (AssetRepository.normalizeRotation(rot) == 0) {
                // Turned all the way round: nothing to send.
                bestEffortLocal("reset rotation") { assetRepository.updateAssetRotation(assetId, userId, 0) }
                syncedRotations += assetId
                return@forEach
            }
            // Saved first, so the rotation survives a failed or unsupported sync.
            assetRepository.updateAssetRotation(assetId, userId, rot)
            if (!editsSupported) return@forEach
            var outcome: AssetRepository.RotationSync? = null
            val ok = step(SyncStep.ROTATION, listOf(assetId)) {
                outcome = assetRepository.syncAssetRotationToServer(assetId, rot)
            }
            when {
                !ok -> failedRotations += assetId
                // Servers older than 2.5.0 can't store rotations: keep it on this device, not a failure.
                outcome == AssetRepository.RotationSync.UNSUPPORTED -> editsSupported = false
                else -> {
                    bestEffortLocal("reset rotation") { assetRepository.updateAssetRotation(assetId, userId, 0) }
                    syncedRotations += assetId
                }
            }
        }

        // 3. Save sync history, counting only what was really applied on the server. Kept items are
        // only counted once everything succeeded, matching when they are marked synced.
        val keptForHistory = if (allServerStepsOk) keptCount else 0
        val anyApplied = (toDelete.isNotEmpty() && deleteOk) || (toLock.isNotEmpty() && lockOk) ||
            (toArchive.isNotEmpty() && archiveOk) || keptForHistory > 0
        if (anyApplied) {
            swipeDecisionRepository.saveSyncHistory(
                userId = userId,
                deletedCount = if (deleteOk) deletedCount else 0,
                bytesSaved = if (deleteOk) deletedSize else 0,
                keptCount = keptForHistory,
                archivedCount = if (archiveOk) toArchive.size else 0,
                lockedCount = if (lockOk) lockedCount else 0
            )
        }

        val succeededDelete = if (deleteOk) toDelete else emptyList()
        val succeededDeleteIds = succeededDelete.toHashSet()
        val deletedAssets = currentAssets.filter { it.id in succeededDeleteIds }

        return@withContext ApplyResult(
            toDelete = succeededDelete,
            toLock = if (lockOk) toLock else emptyList(),
            deletedAssets = deletedAssets,
            failedSteps = failedSteps,
            failedFavoriteIds = failedFavorites,
            syncedRotationIds = syncedRotations,
            failedRotationIds = failedRotations,
            permissionDenied = permissionDenied
        )
    }

    enum class SyncStep { DELETE, ARCHIVE, LOCK, ROTATION, FAVORITES }

    data class ApplyResult(
        val toDelete: List<String>,
        val toLock: List<String>,
        val deletedAssets: List<Asset> = emptyList(),
        val failedSteps: Set<SyncStep> = emptySet(),
        val failedFavoriteIds: Set<String> = emptySet(),
        /** Rotations the server now has (or that turned back to none): drop them from the screen's pending ones. */
        val syncedRotationIds: Set<String> = emptySet(),
        val failedRotationIds: Set<String> = emptySet(),
        val permissionDenied: Boolean = false
    ) {
        val hasFailures: Boolean get() = failedSteps.isNotEmpty()
    }
}
