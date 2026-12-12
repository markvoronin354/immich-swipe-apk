package com.markvoronin.immichswipe.data.repository

import com.markvoronin.immichswipe.data.repository.LocalMediaRepository.Companion.isSameFile
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.domain.model.ExifInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMediaMatchingTest {

    private fun asset(id: String, size: Long?) = Asset(
        id = id, ownerId = "o", fileCreatedAt = "", type = "IMAGE",
        originalFileName = "IMG_0001.jpg", exifInfo = ExifInfo(fileSizeInBytes = size)
    )

    @Test
    fun `a local file with the same name and size matches`() {
        assertTrue(isSameFile(listOf(asset("a", 2_000_000)), localSize = 2_000_000))
    }

    @Test
    fun `a local file with the same name but another size does not match`() {
        // Used to pass with the old 1 MB tolerance.
        assertFalse(isSameFile(listOf(asset("a", 2_000_000)), localSize = 2_000_001))
    }

    @Test
    fun `an asset of unknown size never matches`() {
        assertFalse(isSameFile(listOf(asset("a", null)), localSize = 2_000_000))
        assertFalse(isSameFile(listOf(asset("a", 0)), localSize = 0))
    }

    @Test
    fun `one of several assets sharing the name is enough`() {
        assertTrue(isSameFile(listOf(asset("a", 100), asset("b", 300)), localSize = 300))
    }
}
