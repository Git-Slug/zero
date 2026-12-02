package com.vandam.zero

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import android.view.OrientationEventListener
import android.view.Surface
import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vandam.zero.camera.CameraController
import com.vandam.zero.camera.ColorStyle
import com.vandam.zero.lens.LensProfile
import com.vandam.zero.lens.LensProfiles
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class CameraViewModel : ViewModel() {
    private var cameraController: CameraController? = null
    private var prefs: SharedPreferences? = null

    private val _shutterFlash = MutableStateFlow(false)
    val shutterFlash: StateFlow<Boolean> = _shutterFlash

    private val _crosshairPosition = MutableStateFlow<Pair<Float, Float>?>(null)
    val crosshairPosition: StateFlow<Pair<Float, Float>?> = _crosshairPosition

    private var lastFocusPoint: Pair<Float, Float>? = null
    private var lastFocusTimestamp: Long = 0
    private val focusMemoryTimeoutMs: Long = 3000

    private val _isFocusButtonHeld = MutableStateFlow(false)
    val isFocusButtonHeld: StateFlow<Boolean> = _isFocusButtonHeld

    private val _gridEnabled = MutableStateFlow(false)
    val gridEnabled: StateFlow<Boolean> = _gridEnabled

    private val _previewEnabled = MutableStateFlow(true)
    val previewEnabled: StateFlow<Boolean> = _previewEnabled

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage

    private val _flashEnabled = MutableStateFlow(false)
    val flashEnabled: StateFlow<Boolean> = _flashEnabled

    private val _exposureMode = MutableStateFlow(ExposureMode.AUTO)
    val exposureMode: StateFlow<ExposureMode> = _exposureMode

    private val _sliderMode = MutableStateFlow<SliderMode>(SliderMode.NONE)
    val sliderMode: StateFlow<SliderMode> = _sliderMode

    private val _exposureValue = MutableStateFlow(0f)
    val exposureValue: StateFlow<Float> = _exposureValue

    private val _isoValue = MutableStateFlow(400)
    val isoValue: StateFlow<Int> = _isoValue

    private val _shutterSpeedNs = MutableStateFlow(16_666_666L)
    val shutterSpeedNs: StateFlow<Long> = _shutterSpeedNs

    private val _isoRange = MutableStateFlow(100..3200)
    val isoRange: StateFlow<IntRange> = _isoRange

    private var nativeIsoRange: IntRange = 100..1600

    private val _shutterRange = MutableStateFlow(1_000_000L..1_000_000_000L)
    val shutterRange: StateFlow<LongRange> = _shutterRange

    private val _outputFormat = MutableStateFlow(CameraController.OUTPUT_FORMAT_JPEG)
    val outputFormat: StateFlow<Int> = _outputFormat

    private val _bwMode = MutableStateFlow(false)
    val bwMode: StateFlow<Boolean> = _bwMode

    private val _colorStyle = MutableStateFlow(ColorStyle.RGB)
    val colorStyle: StateFlow<ColorStyle> = _colorStyle

    private val _availableFormats = MutableStateFlow<List<Int>>(emptyList())
    val availableFormats: StateFlow<List<Int>> = _availableFormats

    private val _isFastMode = MutableStateFlow(false)
    val isFastMode: StateFlow<Boolean> = _isFastMode

    private val _cameraHidden = MutableStateFlow(false)
    val cameraHidden: StateFlow<Boolean> = _cameraHidden

    private val _redTextMode = MutableStateFlow(false)
    val redTextMode: StateFlow<Boolean> = _redTextMode

    private val _oisEnabled = MutableStateFlow(true)
    val oisEnabled: StateFlow<Boolean> = _oisEnabled

    private val _uiHidden = MutableStateFlow(false)
    val uiHidden: StateFlow<Boolean> = _uiHidden

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing

    private val _isMetering = MutableStateFlow(false)
    val isMetering: StateFlow<Boolean> = _isMetering

    private val _capturedImageUri = MutableStateFlow<Uri?>(null)
    val capturedImageUri: StateFlow<Uri?> = _capturedImageUri

    private val _capturedImageBitmap = MutableStateFlow<Bitmap?>(null)
    val capturedImageBitmap: StateFlow<Bitmap?> = _capturedImageBitmap

    private val _capturedImageIsPortrait = MutableStateFlow(false)
    val capturedImageIsPortrait: StateFlow<Boolean> = _capturedImageIsPortrait

    private val _lastBenchmark = MutableStateFlow<Pair<Long, Long>?>(null)
    val lastBenchmark: StateFlow<Pair<Long, Long>?> = _lastBenchmark

    // ---- Camera readiness ----
    private val _cameraReady = MutableStateFlow(false)
    val cameraReady: StateFlow<Boolean> = _cameraReady

    // ---- Lens profiles ----
    private val _profiles = MutableStateFlow(LensProfiles.defaults)
    val profiles: StateFlow<List<LensProfile>> = _profiles

    private val _activeProfileIndex = MutableStateFlow(0)
    val activeProfileIndex: StateFlow<Int> = _activeProfileIndex

    /** Big name shown briefly in the middle of the viewfinder after switching. */
    private val _profileBanner = MutableStateFlow<String?>(null)
    val profileBanner: StateFlow<String?> = _profileBanner

    private val _cplEnabled = MutableStateFlow(false)
    val cplEnabled: StateFlow<Boolean> = _cplEnabled

    // ---- Calibration ----
    private val _calibrating = MutableStateFlow(false)
    val calibrating: StateFlow<Boolean> = _calibrating

    private val _calibrationDiopters = MutableStateFlow(LensProfiles.DEFAULT_DIOPTERS)
    val calibrationDiopters: StateFlow<Float> = _calibrationDiopters

    private val _minFocusDiopters = MutableStateFlow(10f)
    val minFocusDiopters: StateFlow<Float> = _minFocusDiopters

    private var resumeJob: Job? = null
    private var captureWatchdogJob: Job? = null
    private var boundController: CameraController? = null
    private var boundTextureView: TextureView? = null

    private var appContext: Context? = null

    private var screenWidth: Float = 0f
    private var screenHeight: Float = 0f

    private var priorPreview: Boolean = true
    private var priorFormat: Int = 0
    private var priorFlash: Boolean = false

    private var orientationEventListener: OrientationEventListener? = null

    // Zero's UI is drawn sideways for holding the phone in landscape with its right edge up
    // (OrientationEventListener reports 270, which maps to ROTATION_90). That is the default
    // until the tilt sensor says otherwise, instead of the always-portrait display rotation.
    private var currentRotation: Int = DEFAULT_ROTATION
    private var lastOrientationDegrees: Int = 0

    companion object {
        private const val TAG = "CameraViewModel"
        private const val ORIENTATION_HYSTERESIS_DEGREES = 10
        private const val DEFAULT_ROTATION = Surface.ROTATION_90
        private const val RESUME_SETTLE_MS = 150L
        private const val CAPTURE_WATCHDOG_MS = 6000L
        private const val CALIBRATION_ZOOM = 3f
    }

    val activeProfile: LensProfile
        get() = _profiles.value.getOrElse(_activeProfileIndex.value) { _profiles.value.first() }

    enum class ExposureMode {
        AUTO,
        MANUAL,
    }

    enum class SliderMode {
        NONE,
        EXPOSURE,
        ISO,
        SHUTTER,
    }

    fun resetShutterFlash() {
        _shutterFlash.value = false
    }

    fun setCapturedImageUri(uri: Uri?) {
        _capturedImageUri.value = uri
    }

    fun clearCapturedImageUri() {
        _capturedImageUri.value = null
        _capturedImageBitmap.value = null
        _capturedImageIsPortrait.value = false
    }

    private fun extractDngThumbnail(uri: Uri): Bitmap? {
        val context = appContext ?: return null
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            val exif = ExifInterface(inputStream)
            val thumbnail = exif.thumbnailBitmap
            if (thumbnail != null) {
                return thumbnail
            }
        }

        val options =
            BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, options)
        }

        val targetSize = 400
        val sampleSize = maxOf(1, minOf(options.outWidth, options.outHeight) / targetSize)

        val decodeOptions =
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
        return context.contentResolver.openInputStream(uri)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, decodeOptions)
        }
    }

    fun showCrosshair(
        x: Float,
        y: Float,
    ) {
        _crosshairPosition.value = Pair(x, y)
    }

    fun hideCrosshair() {
        _crosshairPosition.value = null
    }

    fun setScreenDimensions(
        width: Float,
        height: Float,
    ) {
        screenWidth = width
        screenHeight = height
    }

    fun toggleGrid() {
        _gridEnabled.value = !_gridEnabled.value
        saveSettings()
    }

    fun togglePreview() {
        _previewEnabled.value = !_previewEnabled.value
        _toastMessage.value = if (_previewEnabled.value) "PREVIEW ON" else "PREVIEW OFF"
        saveSettings()
    }

    fun clearToastMessage() {
        _toastMessage.value = null
    }

    fun clearBenchmark() {
        _lastBenchmark.value = null
    }

    fun toggleFlash() {
        if (_isFastMode.value) return
        if (!activeProfile.allowFlash) {
            _toastMessage.value = "NO FLASH"
            return
        }

        _flashEnabled.value = !_flashEnabled.value
        cameraController?.setFlashEnabled(_flashEnabled.value)
        saveSettings()
    }

    fun toggleCameraHidden() {
        _cameraHidden.value = !_cameraHidden.value
        _toastMessage.value = if (_cameraHidden.value) "VIEWFINDER OFF" else "VIEWFINDER ON"
        saveSettings()
    }

    fun toggleRedTextMode(): Boolean {
        val context = appContext ?: return false

        val isGrayscale = isDisplayGrayscale(context)
        if (isGrayscale) return false

        _redTextMode.value = !_redTextMode.value
        _toastMessage.value = if (_redTextMode.value) "RED MODE ON" else "RED MODE OFF"
        saveSettings()
        return true
    }

    fun toggleOis() {
        _oisEnabled.value = !_oisEnabled.value
        cameraController?.setOisEnabled(_oisEnabled.value)
        _toastMessage.value = if (_oisEnabled.value) "OIS ON" else "OIS OFF"
        saveSettings()
    }

    fun toggleUiHidden() {
        _uiHidden.value = !_uiHidden.value
        if (_uiHidden.value) {
            _cameraHidden.value = false
        }
        _toastMessage.value = if (_uiHidden.value) "UI OFF" else "UI ON"
        saveSettings()
    }

    private fun isDisplayGrayscale(context: Context): Boolean {
        val daltonizerEnabled =
            android.provider.Settings.Secure.getInt(
                context.contentResolver,
                "accessibility_display_daltonizer_enabled",
                0,
            )
        val daltonizerMode =
            android.provider.Settings.Secure.getInt(
                context.contentResolver,
                "accessibility_display_daltonizer",
                -1,
            )
        return daltonizerEnabled == 1 && daltonizerMode == 0
    }

    fun toggleExposurePanel() {
        _sliderMode.value =
            if (_sliderMode.value == SliderMode.EXPOSURE) {
                SliderMode.NONE
            } else {
                SliderMode.EXPOSURE
            }
    }

    fun toggleIsoPanel() {
        _sliderMode.value =
            if (_sliderMode.value == SliderMode.ISO) {
                SliderMode.NONE
            } else {
                SliderMode.ISO
            }
    }

    fun toggleShutterPanel() {
        _sliderMode.value =
            if (_sliderMode.value == SliderMode.SHUTTER) {
                SliderMode.NONE
            } else {
                SliderMode.SHUTTER
            }
    }

    fun toggleExposureMode() {
        val newMode =
            if (_exposureMode.value == ExposureMode.AUTO) {
                ExposureMode.MANUAL
            } else {
                ExposureMode.AUTO
            }
        setExposureMode(newMode)
    }

    fun setExposureMode(mode: ExposureMode) {
        _exposureMode.value = mode
        _sliderMode.value = SliderMode.NONE

        if (mode == ExposureMode.AUTO) {
            cameraController?.setAutoExposure(true, _exposureValue.value)
        } else {
            cameraController?.setManualExposure(_isoValue.value, _shutterSpeedNs.value)
        }
        saveSettings()
    }

    fun setExposureValue(ev: Float) {
        _exposureValue.value = ev.coerceIn(-2f, 2f)
        cameraController?.setExposureCompensation(ev)
        saveSettings()
    }

    private var savedEvForMetering: Float = 0f

    fun onMeterButtonPress() {
        if (_exposureMode.value != ExposureMode.AUTO) return
        if (_isMetering.value) return

        val currentEv = _exposureValue.value
        if (currentEv == 0f) return

        _isMetering.value = true
        savedEvForMetering = currentEv
        cameraController?.setCenterSpotMetering(true, tempEv = 0f)
    }

    fun onMeterButtonRelease() {
        if (!_isMetering.value) return

        val evToRestore = savedEvForMetering
        _isMetering.value = false
        cameraController?.setCenterSpotMetering(false, tempEv = evToRestore)
    }

    fun setIsoValue(iso: Int) {
        val range = _isoRange.value
        _isoValue.value = iso.coerceIn(range.first, range.last)
        cameraController?.setManualExposure(_isoValue.value, _shutterSpeedNs.value)
        saveSettings()
    }

    fun setShutterSpeed(ns: Long) {
        val range = _shutterRange.value
        _shutterSpeedNs.value = ns.coerceIn(range.first, range.last)
        cameraController?.setManualExposure(_isoValue.value, _shutterSpeedNs.value)
        saveSettings()
    }

    fun resetExposureToDefault() {
        setExposureValue(0f)
    }

    fun resetIsoToDefault() {
        setIsoValue(400)
    }

    fun resetShutterSpeedToDefault() {
        setShutterSpeed(16_666_666L)
    }

    fun closeAllPanels() {
        _sliderMode.value = SliderMode.NONE
    }

    private fun updateIsoRangeForFormat() {
        val isRaw = _outputFormat.value == CameraController.OUTPUT_FORMAT_RAW
        _isoRange.value =
            if (isRaw) {
                nativeIsoRange
            } else {
                nativeIsoRange.first..(nativeIsoRange.last * 32)
            }
        _isoValue.value = _isoValue.value.coerceIn(_isoRange.value.first, _isoRange.value.last)
    }

    fun initialize(context: Context) {
        appContext = context.applicationContext
        if (prefs == null) {
            prefs = context.getSharedPreferences("camera_settings", Context.MODE_PRIVATE)
            loadSettings()
        }
    }

    private fun loadSettings() {
        prefs?.let { p ->
            _gridEnabled.value = p.getBoolean("grid_enabled", false)
            _previewEnabled.value = p.getBoolean("preview_enabled", true)
            _flashEnabled.value = p.getBoolean("flash_enabled", false)
            _exposureMode.value = ExposureMode.valueOf(p.getString("exposure_mode", "AUTO") ?: "AUTO")
            _exposureValue.value = p.getFloat("exposure_value", 0f)
            _isoValue.value = p.getInt("iso_value", 400)
            _shutterSpeedNs.value = p.getLong("shutter_speed_ns", 16_666_666L)
            _outputFormat.value = p.getInt("output_format", CameraController.OUTPUT_FORMAT_JPEG)
            _bwMode.value = p.getBoolean("bw_mode", false)
            _colorStyle.value = ColorStyle.fromName(p.getString("color_style", null))
                ?: if (p.getBoolean("color_mode_bw", false)) ColorStyle.BW else ColorStyle.RGB
            _isFastMode.value = p.getBoolean("fast_mode", false)
            _redTextMode.value = p.getBoolean("red_text_mode", false)
            _oisEnabled.value = p.getBoolean("ois_enabled", true)
            _uiHidden.value = p.getBoolean("ui_hidden", false)
            _cameraHidden.value = p.getBoolean("camera_hidden", false)
            _profiles.value = LensProfiles.fromJson(p.getString("lens_profiles", null)) ?: LensProfiles.defaults
            _activeProfileIndex.value = p.getInt("active_profile", 0).coerceIn(0, _profiles.value.size - 1)
            _cplEnabled.value = p.getBoolean("cpl_enabled", false)
            currentRotation = p.getInt("last_rotation", DEFAULT_ROTATION)
            if (_uiHidden.value) {
                _toastMessage.value = "UI OFF"
            }
            if (_cameraHidden.value) {
                _toastMessage.value = "VIEWFINDER OFF"
            }
        }
    }

    private fun saveSettings() {
        prefs?.edit()?.apply {
            putBoolean("grid_enabled", _gridEnabled.value)
            putBoolean("preview_enabled", _previewEnabled.value)
            putBoolean("flash_enabled", _flashEnabled.value)
            putString("exposure_mode", _exposureMode.value.name)
            putFloat("exposure_value", _exposureValue.value)
            putInt("iso_value", _isoValue.value)
            putLong("shutter_speed_ns", _shutterSpeedNs.value)
            putInt("output_format", _outputFormat.value)
            putBoolean("bw_mode", _bwMode.value)
            putBoolean("color_mode_bw", _colorStyle.value == ColorStyle.BW)
            putString("color_style", _colorStyle.value.name)
            putBoolean("fast_mode", _isFastMode.value)
            putBoolean("red_text_mode", _redTextMode.value)
            putBoolean("ois_enabled", _oisEnabled.value)
            putBoolean("ui_hidden", _uiHidden.value)
            putBoolean("camera_hidden", _cameraHidden.value)
            putString("lens_profiles", LensProfiles.toJson(_profiles.value))
            putInt("active_profile", _activeProfileIndex.value)
            putBoolean("cpl_enabled", _cplEnabled.value)
            apply()
        }
    }

    fun createPreviewView(context: Context): TextureView {
        if (cameraController == null) {
            cameraController = CameraController(context)
        }
        return cameraController!!.createPreviewView(context)
    }

    private val hfFormatCode = -2

    fun bindCamera(textureView: TextureView) {
        val context = appContext ?: return

        if (cameraController == null) {
            cameraController = CameraController(context)
        }

        // Binding twice to the same controller and view would open the camera twice.
        if (boundController === cameraController && boundTextureView === textureView) {
            Log.d(TAG, "bindCamera: already bound, skipping")
            return
        }
        boundController = cameraController
        boundTextureView = textureView

        setupOrientationListener(context)

        cameraController?.onReadyChanged = { ready -> _cameraReady.value = ready }

        if (_isFastMode.value) {
            _outputFormat.value = CameraController.OUTPUT_FORMAT_JPEG
        }

        if (_outputFormat.value != CameraController.OUTPUT_FORMAT_RAW) {
            _bwMode.value = _colorStyle.value == ColorStyle.BW
        } else {
            _bwMode.value = false
        }

        cameraController?.setInitialOutputFormat(_outputFormat.value)
        cameraController?.setFlashEnabled(_flashEnabled.value)
        cameraController?.setColorStyle(effectiveColorStyle())
        cameraController?.setFastMode(_isFastMode.value)
        cameraController?.setOisEnabled(_oisEnabled.value)
        applyProfileToController()

        cameraController?.bindCamera(
            textureView,
            onFormatsAvailable = { formats ->
                val orderedFormats =
                    if (formats.contains(CameraController.OUTPUT_FORMAT_JPEG)) {
                        val hasRaw = formats.contains(CameraController.OUTPUT_FORMAT_RAW)
                        if (hasRaw) {
                            listOf(CameraController.OUTPUT_FORMAT_JPEG, hfFormatCode, CameraController.OUTPUT_FORMAT_RAW)
                        } else {
                            listOf(CameraController.OUTPUT_FORMAT_JPEG, hfFormatCode)
                        }
                    } else {
                        formats
                    }
                _availableFormats.value = orderedFormats
            },
            onCameraReady = {
                cameraController?.getMinFocusDiopters()?.let { _minFocusDiopters.value = it }
                cameraController?.getIsoRange()?.let { sensorRange ->
                    nativeIsoRange = sensorRange
                    updateIsoRangeForFormat()
                }
                cameraController?.getExposureTimeRange()?.let { _shutterRange.value = it }

                if (_exposureMode.value == ExposureMode.AUTO) {
                    cameraController?.setAutoExposure(true, _exposureValue.value)
                } else {
                    cameraController?.setManualExposure(_isoValue.value, _shutterSpeedNs.value)
                }
            },
        )
    }

    private fun setupOrientationListener(context: Context) {
        orientationEventListener?.disable()

        // The activity is portrait-locked, so the display always reports portrait. Starting from
        // that is what saved sideways photos right after opening. Start from the last known
        // physical orientation instead (landscape by default) and let the tilt sensor correct it.
        cameraController?.setRotation(currentRotation)
        Log.d(TAG, "Rotation initialized to: $currentRotation")

        orientationEventListener =
            object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN) {
                        // Phone is flat (aiming straight down or up): keep the last known angle.
                        return
                    }

                    lastOrientationDegrees = orientation

                    val rotation = calculateRotationWithHysteresis(orientation, currentRotation)

                    if (rotation != currentRotation) {
                        currentRotation = rotation
                        cameraController?.setRotation(rotation)
                        prefs?.edit()?.putInt("last_rotation", rotation)?.apply()
                        Log.d(TAG, "Rotation updated to: $rotation (orientation: $orientation°)")
                    }
                }
            }

        orientationEventListener?.enable()
    }

    private fun calculateRotationWithHysteresis(
        orientation: Int,
        currentRotation: Int,
    ): Int {
        val h = ORIENTATION_HYSTERESIS_DEGREES

        val distanceFromCurrent =
            when (currentRotation) {
                Surface.ROTATION_0 -> minOf(orientation, 360 - orientation)
                Surface.ROTATION_270 -> kotlin.math.abs(orientation - 90)
                Surface.ROTATION_180 -> kotlin.math.abs(orientation - 180)
                Surface.ROTATION_90 -> kotlin.math.abs(orientation - 270)
                else -> 90
            }

        if (distanceFromCurrent <= 45 + h) {
            return currentRotation
        }

        return when {
            orientation >= 315 || orientation < 45 -> Surface.ROTATION_0
            orientation in 45 until 135 -> Surface.ROTATION_270
            orientation in 135 until 225 -> Surface.ROTATION_180
            else -> Surface.ROTATION_90
        }
    }

    fun toggleOutputFormat() {
        if (_isCapturing.value || _isSaving.value) return

        val formats = _availableFormats.value
        if (formats.isEmpty()) return

        val currentOption =
            when {
                _isFastMode.value -> hfFormatCode
                else -> _outputFormat.value
            }
        val currentIndex = formats.indexOf(currentOption).takeIf { it >= 0 } ?: 0
        val nextIndex = (currentIndex + 1) % formats.size
        val newOption = formats[nextIndex]

        when (newOption) {
            hfFormatCode -> {
                priorPreview = _previewEnabled.value
                priorFormat = _outputFormat.value
                priorFlash = _flashEnabled.value

                _isFastMode.value = true
                _outputFormat.value = CameraController.OUTPUT_FORMAT_JPEG
                _bwMode.value = _colorStyle.value == ColorStyle.BW
                _flashEnabled.value = false
                updateIsoRangeForFormat()

                cameraController?.setFastMode(true)
                cameraController?.setColorStyle(effectiveColorStyle())
                cameraController?.setFlashEnabled(false)
                cameraController?.setOutputFormat(CameraController.OUTPUT_FORMAT_JPEG)
            }

            CameraController.OUTPUT_FORMAT_RAW -> {
                if (_isFastMode.value) {
                    _isFastMode.value = false
                    _previewEnabled.value = priorPreview
                    _flashEnabled.value = priorFlash
                    cameraController?.setFastMode(false)
                    cameraController?.setFlashEnabled(priorFlash)
                }

                _bwMode.value = false
                _outputFormat.value = CameraController.OUTPUT_FORMAT_RAW
                updateIsoRangeForFormat()
                cameraController?.setColorStyle(ColorStyle.RGB)
                cameraController?.setOutputFormat(CameraController.OUTPUT_FORMAT_RAW)
            }

            else -> {
                if (_isFastMode.value) {
                    _isFastMode.value = false
                    _previewEnabled.value = priorPreview
                    _flashEnabled.value = priorFlash
                    cameraController?.setFastMode(false)
                    cameraController?.setFlashEnabled(priorFlash)
                }

                _bwMode.value = _colorStyle.value == ColorStyle.BW
                _outputFormat.value = newOption
                updateIsoRangeForFormat()
                cameraController?.setColorStyle(effectiveColorStyle())
                cameraController?.setOutputFormat(newOption)
            }
        }
        applyProfileToController()
        saveSettings()
    }

    fun setOutputFormat(format: Int) {
        _outputFormat.value = format
        cameraController?.setOutputFormat(format)
        saveSettings()
    }

    fun toggleColorMode() {
        if (_isCapturing.value || _isSaving.value) return
        if (_outputFormat.value == CameraController.OUTPUT_FORMAT_RAW) return

        _colorStyle.value = _colorStyle.value.next()
        _bwMode.value = _colorStyle.value == ColorStyle.BW
        cameraController?.setColorStyle(effectiveColorStyle())
        saveSettings()
    }

    fun isRawMode(): Boolean = _outputFormat.value == CameraController.OUTPUT_FORMAT_RAW

    /** RAW always saves untouched, so the look only applies to JPEG/HF. */
    private fun effectiveColorStyle(): ColorStyle =
        if (_outputFormat.value == CameraController.OUTPUT_FORMAT_RAW) ColorStyle.RGB else _colorStyle.value

    fun getFormatName(
        format: Int,
        fastMode: Boolean = false,
    ): String {
        if (fastMode) return "HF"
        return when (format) {
            CameraController.OUTPUT_FORMAT_JPEG -> "JPG"
            CameraController.OUTPUT_FORMAT_RAW -> "RAW"
            hfFormatCode -> "HF"
            else -> "???"
        }
    }

    fun onShutterButtonPress() {
        val controller = cameraController ?: return

        if (controller.hasPendingCaptures() || _isMetering.value) {
            return
        }

        if (!controller.isReady()) {
            // Don't pretend to shoot into a dead camera. Kick a reopen and tell the user.
            _toastMessage.value = "NOT READY"
            controller.ensureOpen()
            return
        }

        lastFocusTimestamp = System.currentTimeMillis()
        _isCapturing.value = true
        startCaptureWatchdog()

        if (_isFastMode.value) {
            controller.takePhoto(
                onCaptureStarted = {
                    _isCapturing.value = false
                    _isSaving.value = true
                    _shutterFlash.value = true
                },
                onPreviewReady = { bitmap ->
                    if (bitmap != null && _previewEnabled.value) {
                        _capturedImageIsPortrait.value = bitmap.height > bitmap.width
                        _capturedImageBitmap.value = bitmap
                    }
                    _isSaving.value = false
                },
                onComplete = { uri -> if (uri == null) onCaptureFailed() },
                onBenchmark = { shutterMs, saveMs ->
                    _lastBenchmark.value = Pair(shutterMs, saveMs)
                },
            )
            return
        }

        viewModelScope.launch {
            controller.takePhoto(
                onCaptureStarted = {
                    _isCapturing.value = false
                    _isSaving.value = true
                    _shutterFlash.value = true
                },
                onPreviewReady = { bitmap ->
                    if (bitmap != null && _previewEnabled.value) {
                        _capturedImageIsPortrait.value = bitmap.height > bitmap.width
                        _capturedImageBitmap.value = bitmap
                    }
                    if (_outputFormat.value != CameraController.OUTPUT_FORMAT_RAW) {
                        _isSaving.value = false
                    }
                },
                onComplete = { uri ->
                    if (uri == null) {
                        onCaptureFailed()
                        return@takePhoto
                    }
                    if (_outputFormat.value == CameraController.OUTPUT_FORMAT_RAW) {
                        if (uri != null && _previewEnabled.value && _capturedImageBitmap.value == null) {
                            val thumbnail = extractDngThumbnail(uri)
                            if (thumbnail != null) {
                                _capturedImageIsPortrait.value = thumbnail.height > thumbnail.width
                                _capturedImageBitmap.value = thumbnail
                            }
                        }
                        _isSaving.value = false
                    }
                },
                onBenchmark = { shutterMs, saveMs ->
                    _lastBenchmark.value = Pair(shutterMs, saveMs)
                },
            )
        }
    }

    fun onFocusButtonPress() {
        if (_isFastMode.value) return
        if (isFocusLocked()) return
        if (_isMetering.value) return

        _isFocusButtonHeld.value = true

        val currentTime = System.currentTimeMillis()
        if (lastFocusPoint != null && currentTime - lastFocusTimestamp > focusMemoryTimeoutMs) {
            lastFocusPoint = null
        }

        val (focusX, focusY) =
            if (lastFocusPoint != null) {
                lastFocusPoint!!
            } else if (screenWidth > 0 && screenHeight > 0) {
                val centerX = screenWidth / 2f
                val centerY = screenHeight / 2f
                lastFocusPoint = Pair(centerX, centerY)
                Pair(centerX, centerY)
            } else {
                return
            }

        lastFocusTimestamp = currentTime
        showCrosshair(focusX, focusY)
        cameraController?.onTapToFocus(focusX, focusY, screenWidth, screenHeight)
    }

    fun onFocusButtonRelease() {
        _isFocusButtonHeld.value = false
        hideCrosshair()
    }

    fun onTapToFocus(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ) {
        if (_isFastMode.value) return
        if (isFocusLocked()) return
        if (_isMetering.value) return
        lastFocusPoint = Pair(x, y)
        lastFocusTimestamp = System.currentTimeMillis()
        showCrosshair(x, y)
        cameraController?.onTapToFocus(x, y, width, height)
    }

    fun toggleFastMode() {
        if (_isCapturing.value || _isSaving.value) return

        val enable = !_isFastMode.value

        if (enable) {
            priorPreview = _previewEnabled.value
            priorFormat = _outputFormat.value

            _isFastMode.value = true
            _bwMode.value = false
            _outputFormat.value = CameraController.OUTPUT_FORMAT_JPEG

            cameraController?.setFastMode(true)
            cameraController?.setColorStyle(ColorStyle.RGB)
            cameraController?.setOutputFormat(CameraController.OUTPUT_FORMAT_JPEG)
        } else {
            _isFastMode.value = false
            _previewEnabled.value = priorPreview
            _outputFormat.value = priorFormat

            cameraController?.setFastMode(false)
            cameraController?.setOutputFormat(priorFormat)
        }

        applyProfileToController()
        saveSettings()
    }

    fun hasPendingCaptures(): Boolean = cameraController?.hasPendingCaptures() ?: false

    fun onPause() {
        resumeJob?.cancel()
        resumeJob = null
        if (_calibrating.value) endCalibration()
        orientationEventListener?.disable()
        _cameraReady.value = false
        cameraController?.shutdown()
        cameraController = null
        boundController = null
        boundTextureView = null
    }

    /**
     * Waking from the lock screen often fires resume, pause, resume in quick succession.
     * Waiting a beat before opening the camera means a bounce cancels cleanly instead of
     * shutting the camera down halfway through opening.
     */
    fun onResume(textureView: TextureView?) {
        val tv = textureView ?: return
        resumeJob?.cancel()
        resumeJob =
            viewModelScope.launch {
                delay(RESUME_SETTLE_MS)
                val context = appContext ?: return@launch
                if (cameraController == null) {
                    cameraController = CameraController(context)
                }
                bindCamera(tv)
            }
    }

    private fun startCaptureWatchdog() {
        captureWatchdogJob?.cancel()
        captureWatchdogJob =
            viewModelScope.launch {
                delay(CAPTURE_WATCHDOG_MS)
                if (_isCapturing.value) {
                    Log.w(TAG, "Capture watchdog: shutter never fired, resetting")
                    onCaptureFailed()
                }
            }
    }

    private fun onCaptureFailed() {
        captureWatchdogJob?.cancel()
        _isCapturing.value = false
        _isSaving.value = false
        _toastMessage.value = "RETRY"
        cameraController?.ensureOpen()
    }

    // ===================
    // LENS PROFILES
    // ===================

    private fun isFocusLocked(): Boolean = _calibrating.value || activeProfile.fixedFocus

    private fun applyProfileToController() {
        val controller = cameraController ?: return
        val p = activeProfile
        val cpl = _cplEnabled.value
        controller.setLensProfile(
            fixedDiopters = if (p.fixedFocus) p.focusDiopters else null,
            squeezeFactor = p.squeeze,
            make = p.lensMake,
            model = p.lensModel?.let { if (cpl) it + LensProfiles.CPL_MODEL_SUFFIX else it },
            tag = if (cpl) p.fileTag + LensProfiles.CPL_FILE_SUFFIX else p.fileTag,
        )
        // Moment lenses cover the LED, so flash is only allowed where the profile says so.
        controller.setFlashEnabled(p.allowFlash && _flashEnabled.value && !_isFastMode.value)
        if (p.fixedFocus) hideCrosshair()
    }

    fun nextProfile() = selectProfile(_activeProfileIndex.value + 1)

    fun previousProfile() = selectProfile(_activeProfileIndex.value - 1)

    private fun selectProfile(index: Int) {
        if (_calibrating.value || _isCapturing.value || _isSaving.value) return
        val count = _profiles.value.size
        if (count == 0) return
        val wrapped = ((index % count) + count) % count
        _activeProfileIndex.value = wrapped
        _profileBanner.value = activeProfile.name
        applyProfileToController()
        saveSettings()
    }

    fun clearProfileBanner() {
        _profileBanner.value = null
    }

    fun toggleCpl() {
        _cplEnabled.value = !_cplEnabled.value
        _toastMessage.value = if (_cplEnabled.value) "CPL ON" else "CPL OFF"
        applyProfileToController()
        saveSettings()
    }

    // ===================
    // CALIBRATION
    // ===================

    fun startCalibration() {
        if (_isCapturing.value || _isSaving.value) return
        val controller = cameraController ?: return
        closeAllPanels()
        hideCrosshair()
        _calibrationDiopters.value = activeProfile.focusDiopters.coerceIn(0f, _minFocusDiopters.value)
        _calibrating.value = true
        controller.setFocusDistance(_calibrationDiopters.value)
        controller.setPreviewZoom(CALIBRATION_ZOOM)
    }

    fun setCalibrationDiopters(diopters: Float) {
        if (!_calibrating.value) return
        val clamped = diopters.coerceIn(0f, _minFocusDiopters.value)
        _calibrationDiopters.value = clamped
        cameraController?.setFocusDistance(clamped)
    }

    /** Saves the current lens position to the active profile (makes it fixed focus). */
    fun saveCalibration() {
        if (!_calibrating.value) return
        updateActiveProfile {
            it.copy(fixedFocus = true, focusDiopters = _calibrationDiopters.value, calibrated = true)
        }
        _toastMessage.value = "SAVED"
        endCalibration()
    }

    /** Switches the active profile back to autofocus (handy for macro). */
    fun setActiveProfileAutofocus() {
        if (!_calibrating.value) return
        updateActiveProfile { it.copy(fixedFocus = false) }
        _toastMessage.value = "AUTOFOCUS"
        endCalibration()
    }

    fun cancelCalibration() {
        if (!_calibrating.value) return
        endCalibration()
    }

    private fun endCalibration() {
        _calibrating.value = false
        cameraController?.setPreviewZoom(1f)
        applyProfileToController()
    }

    private fun updateActiveProfile(transform: (LensProfile) -> LensProfile) {
        val index = _activeProfileIndex.value
        _profiles.value =
            _profiles.value.mapIndexed { i, profile -> if (i == index) transform(profile) else profile }
        saveSettings()
    }

    override fun onCleared() {
        super.onCleared()
        orientationEventListener?.disable()
        orientationEventListener = null
        cameraController?.shutdown()
    }
}
