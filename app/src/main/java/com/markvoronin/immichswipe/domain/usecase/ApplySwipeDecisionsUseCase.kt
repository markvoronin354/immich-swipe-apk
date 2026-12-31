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

        // Immich only lets a photo's owner change it, so each owner's photos are sent apart, with that
        // owner's key (null is the active account). One owner failing doesn't hold back the others.
        val owners = assetRepository.otherOwnersOf(
            (toDelete + toArchive + toLock + localFavorites.keys + localRotations.keys).distinct(), userId
        )

        // Returns the ids that were sent.
        suspend fun stepPerOwner(
            kind: SyncStep,
            ids: List<String>,
            keepsPending: Boolean = true,
            block: suspend (List<String>, String?) -> Unit
        ): List<String> = ids.groupBy { owners[it] }.flatMap { (ownerId, owned) ->
            if (step(kind, if (keepsPending) owned else emptyList()) { block(owned, ownerId) }) owned else emptyList()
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
            val sent = stepPerOwner(SyncStep.FAVORITES, ids, keepsPending = false) { owned, ownerId ->
                assetRepository.updateAssets(owned, isFavorite = isFavorite, ownerId = ownerId)
            }
            if (sent.isNotEmpty()) {
                bestEffortLocal("clear sent favorites") {
                    swipeDecisionRepository.markFavoritesAsSynced(sent, userId, isFavorite)
                }
            }
            failedFavorites += ids - sent.toHashSet()
        }

        // 1. Delete on server (and local cache via AssetRepository)
        val deleted = stepPerOwner(SyncStep.DELETE, toDelete) { owned, ownerId ->
            assetRepository.deleteAssets(owned, ownerId)
            // These decisions are no longer relevant once the assets are gone. The server step already
            // succeeded, so a local failure here is only logged.
            bestEffortLocal("remove delete decisions") { swipeDecisionRepository.removeDecisions(owned, userId) }
            bestEffortLocal("remove favorites of deleted assets") {
                swipeDecisionRepository.removePendingFavorites(owned, userId)
            }
        }
        val deletedIds = deleted.toHashSet()
        val deleteOk = deleted.size == toDelete.size
        // Still there, so their favorites are still waiting too.
        failedFavorites += localFavorites.keys.filter { it in deleting && it !in deletedIds }

        // 1b. Sync archive decisions to Immich server
        val archived = stepPerOwner(SyncStep.ARCHIVE, toArchive) { owned, ownerId ->
            assetRepository.updateAssets(owned, visibility = "archive", ownerId = ownerId)
        }

        // 1c. Sync lock decisions to Immich server (Immich API expects "locked" for locked/hidden assets)
        val locked = stepPerOwner(SyncStep.LOCK, toLock) { owned, ownerId ->
            assetRepository.updateAssets(owned, visibility = "locked", ownerId = ownerId)
            bestEffortLocal("clean up locked assets") {
                assetRepository.deleteLocalAssets(owned)
                swipeDecisionRepository.removeDecisions(owned, userId)
            }
        }

        // 2. Mark decisions as synced only when their server step succeeded (KEEP, ARCHIVE). Kept items
        // have no server step, so they wait until everything succeeded and are counted by the retry.
        val lockOk = locked.size == toLock.size
        val allServerStepsOk = deleteOk && archived.size == toArchive.size && lockOk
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
                outcome = assetRepository.syncAssetRotationToServer(assetId, rot, owners[assetId])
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
        val deletedAssets = currentAssets.filter { it.id in deletedIds }
        if (deleted.size + locked.size + archived.size + keptForHistory > 0) {
            swipeDecisionRepository.saveSyncHistory(
                userId = userId,
                deletedCount = if (deleteOk) deletedCount else deleted.size,
                bytesSaved = if (deleteOk) deletedSize else deletedAssets.sumOf { it.exifInfo?.fileSizeInBytes ?: 0L },
                keptCount = keptForHistory,
                archivedCount = archived.size,
                lockedCount = if (lockOk) lockedCount else locked.size
            )
        }

        return@withContext ApplyResult(
            toDelete = deleted,
            toLock = locked,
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
