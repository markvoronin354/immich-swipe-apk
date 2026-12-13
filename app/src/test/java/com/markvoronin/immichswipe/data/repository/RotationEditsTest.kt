package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.data.api.AssetEditAction
import com.markvoronin.immichswipe.data.api.AssetEditActionItem
import com.markvoronin.immichswipe.data.api.AssetEditsResponse
import com.markvoronin.immichswipe.data.api.EditAssetRequest
import com.markvoronin.immichswipe.data.api.ImmichApi
import com.markvoronin.immichswipe.data.repository.AssetRepository.Companion.withRotationAdded
import com.markvoronin.immichswipe.testutil.RecordedCall
import com.markvoronin.immichswipe.testutil.fake
import com.markvoronin.immichswipe.testutil.testSessionManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RotationEditsTest {

    private fun rotate(angle: Number) = AssetEditActionItem(AssetEditAction.rotate, mapOf("angle" to angle))
    private val crop = AssetEditActionItem(AssetEditAction.crop, mapOf("x" to 0, "y" to 0, "width" to 10, "height" to 10))

    @Test
    fun `an unedited photo gets a single rotate`() {
        assertEquals(listOf(rotate(90)), withRotationAdded(emptyList(), 90))
    }

    @Test
    fun `a trailing rotate is combined`() {
        // Gson reads numbers as doubles.
        assertEquals(listOf(rotate(180)), withRotationAdded(listOf(rotate(90.0)), 90))
    }

    @Test
    fun `rotations that add up to none remove the rotate`() {
        assertEquals(emptyList<AssetEditActionItem>(), withRotationAdded(listOf(rotate(90.0)), 270))
        assertEquals(listOf(crop), withRotationAdded(listOf(crop, rotate(180.0)), 180))
    }

    @Test
    fun `a crop is kept and the rotation goes after it`() {
        assertEquals(listOf(crop, rotate(270)), withRotationAdded(listOf(crop), -90))
    }

    @Test
    fun `no turn leaves the edits alone`() {
        assertEquals(listOf(crop), withRotationAdded(listOf(crop), 360))
    }

    private fun repoWithEdits(current: List<AssetEditActionItem>, calls: MutableList<RecordedCall>): AssetRepository {
        val api = fake<ImmichApi>(calls) { name, _ ->
            when (name) {
                "getAssetEdits" -> AssetEditsResponse(assetId = "a", edits = current)
                else -> Unit
            }
        }
        return AssetRepository(testSessionManager(), api)
    }

    @Test
    fun `turning a rotated photo back to its original removes the server edit`() = runBlocking {
        val calls = mutableListOf<RecordedCall>()
        val result = repoWithEdits(listOf(rotate(90.0)), calls).syncAssetRotationToServer("a", 270)

        assertEquals(AssetRepository.RotationSync.SYNCED, result)
        assertEquals(listOf("getAssetEdits", "removeAssetEdits"), calls.map { it.name })
    }

    @Test
    fun `a rotation is added to the edits already on the server`() = runBlocking {
        val calls = mutableListOf<RecordedCall>()
        repoWithEdits(listOf(crop), calls).syncAssetRotationToServer("a", 90)

        val sent = calls.single { it.name == "editAsset" }.args[1] as EditAssetRequest
        assertEquals(listOf(crop, rotate(90)), sent.edits)
        assertTrue(calls.none { it.name == "removeAssetEdits" })
    }
}
