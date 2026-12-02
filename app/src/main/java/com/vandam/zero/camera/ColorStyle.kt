package com.vandam.zero.camera

/**
 * Global color look, cycled with the RGB/BW button. RAW always saves untouched.
 *
 * - RGB: Zero's minimal-processing color.
 * - BW: Zero's original grayscale (luma only).
 * - SEPIA: grayscale toned warm, done on the luma/chroma data so it costs nothing extra.
 * - IRID: a light oil-on-water shimmer; colors drift with brightness and position.
 */
enum class ColorStyle(
    val label: String,
) {
    RGB("RGB"),
    BW("BW"),
    SEPIA("SEPIA"),
    IRID("IRID"),
    ;

    fun next(): ColorStyle = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromName(name: String?): ColorStyle? = entries.firstOrNull { it.name == name }
    }
}
