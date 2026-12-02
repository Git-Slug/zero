package com.vandam.zero.lens

import org.json.JSONArray
import org.json.JSONObject

/**
 * One physical lens setup the camera can be dialed in for.
 *
 * @param id Stable identifier used for persistence.
 * @param name Full name shown in the switch banner and calibration screen.
 * @param shortName Short label for the status panel (keep it to ~7 characters).
 * @param fileTag Appended to saved file names, e.g. ZERO_20261201_120000_TELE58.jpg.
 * @param lensMake Written to EXIF LensMake (null = leave empty).
 * @param lensModel Written to EXIF LensModel and the DNG description (null = leave empty).
 * @param fixedFocus True = autofocus off, lens parked at [focusDiopters]. False = normal autofocus.
 * @param focusDiopters Lens position in diopters (0 = infinity, larger = closer).
 * @param calibrated True once the focus has been dialed in on this phone.
 * @param squeeze Anamorphic squeeze factor. 1.0 = normal lens.
 * @param allowFlash False when the lens physically blocks the LED.
 */
data class LensProfile(
    val id: String,
    val name: String,
    val shortName: String,
    val fileTag: String,
    val lensMake: String?,
    val lensModel: String?,
    val fixedFocus: Boolean,
    val focusDiopters: Float,
    val calibrated: Boolean,
    val squeeze: Float,
    val allowFlash: Boolean,
) {
    val isAnamorphic: Boolean get() = squeeze > 1.01f

    fun toJson(): JSONObject =
        JSONObject().apply {
            put("id", id)
            put("name", name)
            put("shortName", shortName)
            put("fileTag", fileTag)
            put("lensMake", lensMake ?: JSONObject.NULL)
            put("lensModel", lensModel ?: JSONObject.NULL)
            put("fixedFocus", fixedFocus)
            put("focusDiopters", focusDiopters.toDouble())
            put("calibrated", calibrated)
            put("squeeze", squeeze.toDouble())
            put("allowFlash", allowFlash)
        }

    companion object {
        fun fromJson(o: JSONObject): LensProfile =
            LensProfile(
                id = o.getString("id"),
                name = o.getString("name"),
                shortName = o.getString("shortName"),
                fileTag = o.getString("fileTag"),
                lensMake = if (o.isNull("lensMake")) null else o.getString("lensMake"),
                lensModel = if (o.isNull("lensModel")) null else o.getString("lensModel"),
                fixedFocus = o.getBoolean("fixedFocus"),
                focusDiopters = o.getDouble("focusDiopters").toFloat(),
                calibrated = o.optBoolean("calibrated", false),
                squeeze = o.optDouble("squeeze", 1.0).toFloat(),
                allowFlash = o.optBoolean("allowFlash", false),
            )
    }
}

object LensProfiles {
    /** Zero's original hyperfocal setting, used as the starting point before calibration. */
    const val DEFAULT_DIOPTERS = 0.45f

    const val CPL_MODEL_SUFFIX = " + PolarPro CPL"
    const val CPL_FILE_SUFFIX = "_CPL"

    private fun moment(
        id: String,
        name: String,
        shortName: String,
        fileTag: String,
        model: String,
        squeeze: Float = 1f,
        fixedFocus: Boolean = true,
    ) = LensProfile(
        id = id,
        name = name,
        shortName = shortName,
        fileTag = fileTag,
        lensMake = "Moment",
        lensModel = model,
        fixedFocus = fixedFocus,
        focusDiopters = DEFAULT_DIOPTERS,
        calibrated = false,
        squeeze = squeeze,
        allowFlash = false,
    )

    val defaults: List<LensProfile> =
        listOf(
            LensProfile(
                id = "native",
                name = "Native",
                shortName = "NATIVE",
                fileTag = "NATIVE",
                lensMake = "Light",
                lensModel = "Light Phone III Native",
                fixedFocus = false,
                focusDiopters = DEFAULT_DIOPTERS,
                calibrated = false,
                squeeze = 1f,
                allowFlash = true,
            ),
            moment("tele58", "Tele 58mm", "TELE", "TELE58", "Tele 58mm"),
            moment("ana_blue", "Anamorphic Blue", "ANA BLU", "ANA133B", "Anamorphic 1.33x Blue Flare", squeeze = 1.33f),
            moment("ana_gold", "Anamorphic Gold", "ANA GLD", "ANA133G", "Anamorphic 1.33x Gold Flare", squeeze = 1.33f),
            moment("wide18", "Wide 18mm", "WIDE", "WIDE18", "Wide 18mm"),
            moment("fisheye14", "Fisheye 14mm", "FISH", "FISH14", "Fisheye 14mm"),
            // Macro works a few centimeters out, so it keeps autofocus until calibrated.
            moment("macro10", "Macro 10x", "MACRO", "MACRO10", "Macro 10x", fixedFocus = false),
        )

    fun toJson(profiles: List<LensProfile>): String = JSONArray().apply { profiles.forEach { put(it.toJson()) } }.toString()

    /** Returns null if the stored data is missing or unreadable. */
    fun fromJson(json: String?): List<LensProfile>? {
        if (json.isNullOrBlank()) return null
        return try {
            val array = JSONArray(json)
            val list = (0 until array.length()).map { LensProfile.fromJson(array.getJSONObject(it)) }
            list.ifEmpty { null }
        } catch (e: Exception) {
            null
        }
    }

    /** Human-readable focus distance for a diopter value. */
    fun formatDistance(diopters: Float): String {
        if (diopters <= 0.01f) return "INF"
        val meters = 1f / diopters
        return if (meters >= 1f) {
            "%.1fm".format(meters)
        } else {
            "%dcm".format((meters * 100f).toInt())
        }
    }
}
