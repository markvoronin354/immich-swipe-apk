package com.markvoronin.immichswipe.feature.home.components

import com.markvoronin.immichswipe.core.WHATS_NEW_RELEASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseNotesTest {

    private val versions = AllReleaseNotes.map { it.version }

    @Test
    fun `the release that pops up after an update has notes`() {
        assertTrue(WHATS_NEW_RELEASE in versions)
    }

    @Test
    fun `releases are listed once, the newest first`() {
        val newestFirst = versions.distinct().sortedWith(
            compareByDescending<String> { it.part(0) }.thenByDescending { it.part(1) }.thenByDescending { it.part(2) }
        )
        assertEquals(newestFirst, versions)
    }

    @Test
    fun `small updates are listed with their release, in order`() {
        AllReleaseNotes.forEach { release ->
            assertEquals("${release.version} has to be listed with its release", 0, release.version.part(2))
            val updates = release.updates.map { it.version }
            updates.forEach { assertEquals(release.version.substringBeforeLast('.'), it.substringBeforeLast('.')) }
            assertEquals(updates.map { it.part(2) }.filter { it > 0 }.distinct().sorted(), updates.map { it.part(2) })
        }
    }

    @Test
    fun `no two notes share a text`() {
        val texts = AllReleaseNotes.flatMap { listOf(it) + it.updates }.flatMap { release -> release.items.flatMap { listOf(it.title, it.text) } }
        assertEquals(texts.distinct(), texts)
    }

    private fun String.part(index: Int) = split('.')[index].toInt()
}
