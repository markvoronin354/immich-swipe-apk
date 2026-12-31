package com.markvoronin.immichswipe.core

/**
 * The release whose notes pop up after updating to it. Only to be changed for a release that has something to show, once it
 * has its own entry in `AllReleaseNotes`: after any other update the popup stays away.
 */
const val WHATS_NEW_RELEASE = "5.1.0"

/**
 * What to remember at the start of the app as the last release whose news was [seen]. Nothing is new to someone who just
 * installed the app. Someone who [usedBefore] still has to see it.
 */
internal fun whatsNewSeenAtStart(seen: String?, usedBefore: Boolean): String? = seen ?: WHATS_NEW_RELEASE.takeUnless { usedBefore }
