package com.markvoronin.immichswipe.domain.model

/** The Immich release reported by `GET /api/server/version`. */
data class ServerVersion(
    val major: Int = 0,
    val minor: Int = 0,
    val patch: Int = 0
) : Comparable<ServerVersion> {

    override fun compareTo(other: ServerVersion): Int =
        compareValuesBy(this, other, ServerVersion::major, ServerVersion::minor, ServerVersion::patch)

    /** Whether the app can be used safely with this server. */
    val isSupported: Boolean get() = this >= MINIMUM

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        /** First release with `PUT /api/assets/{id}/edits`, which saves a photo's rotation. */
        val ROTATION_EDITS = ServerVersion(2, 5, 0)

        /**
         * The oldest release the app can be used with. Servers drop fields they don't know and still report success:
         * before 1.135 the album filter was one of them, so an album could show the whole library, and before 1.133
         * so was `visibility`, so archiving and locking did nothing.
         */
        val MINIMUM = ServerVersion(1, 135, 0)
    }
}
