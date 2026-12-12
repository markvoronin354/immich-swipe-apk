package com.markvoronin.immichswipe.domain.model

// Like Album, these stay nullable where the server may leave a field out: Gson ignores the Kotlin defaults.

/** A person Immich recognised, or one made by hand. An unnamed person has a blank [name]. */
data class Person(
    val id: String,
    val name: String? = null
)

/**
 * A face on an asset. The box corners are pixels of an [imageWidth] x [imageHeight] picture,
 * which [left], [top], [right] and [bottom] turn into fractions of it (0 to 1).
 */
data class AssetFace(
    val id: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val boundingBoxX1: Int,
    val boundingBoxY1: Int,
    val boundingBoxX2: Int,
    val boundingBoxY2: Int,
    val person: Person? = null
) {
    val left: Float get() = boundingBoxX1.toFloat() / imageWidth.coerceAtLeast(1)
    val top: Float get() = boundingBoxY1.toFloat() / imageHeight.coerceAtLeast(1)
    val right: Float get() = boundingBoxX2.toFloat() / imageWidth.coerceAtLeast(1)
    val bottom: Float get() = boundingBoxY2.toFloat() / imageHeight.coerceAtLeast(1)
}
