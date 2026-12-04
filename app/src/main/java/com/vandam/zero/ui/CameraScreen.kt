package com.vandam.zero.ui

import android.Manifest
import android.os.Build
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.vandam.zero.BuildConfig
import com.vandam.zero.CameraViewModel
import com.vandam.zero.R
import com.vandam.zero.camera.CameraController
import com.vandam.zero.camera.ColorStyle
import com.vandam.zero.lens.LensProfile
import com.vandam.zero.lens.LensProfiles
import com.vandam.zero.ui.components.Crosshair
import com.vandam.zero.ui.components.ExposureSlider
import com.vandam.zero.ui.components.GridOverlay
import com.vandam.zero.ui.components.IsoSlider
import com.vandam.zero.ui.components.MeterCrosshair
import com.vandam.zero.ui.components.ShutterSpeedSlider
import com.vandam.zero.ui.components.formatShutterSpeed
import com.vandam.zero.ui.components.rotateVertically
import com.vandam.zero.ui.theme.CameraColors
import com.vandam.zero.ui.theme.CameraDimens
import com.vandam.zero.ui.theme.CameraTiming
import com.vandam.zero.ui.theme.CameraTypography
import kotlinx.coroutines.delay

/**
 * Main camera screen composable that handles permissions and displays the camera UI.
 *
 * @param viewModel The CameraViewModel instance.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraScreen(viewModel: CameraViewModel = viewModel()) {
    val permissions =
        mutableListOf(Manifest.permission.CAMERA).apply {
            if (Build.VERSION.SDK_INT <= 28) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }

    val permissionsState = rememberMultiplePermissionsState(permissions = permissions)

    LaunchedEffect(Unit) {
        permissionsState.launchMultiplePermissionRequest()
    }

    if (permissionsState.allPermissionsGranted) {
        CameraContent(viewModel)
    } else {
        PermissionDeniedContent()
    }
}

/**
 * Content displayed when camera permission is not granted.
 */
@Composable
private fun PermissionDeniedContent() {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(CameraColors.background)
                .padding(CameraDimens.screenPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Camera permission is required to use this app.",
            color = CameraColors.onSurface,
            textAlign = TextAlign.Center,
            style = CameraTypography.permissionText,
        )
    }
}

/**
 * Main camera content composable containing the camera preview and controls.
 *
 * @param viewModel The CameraViewModel instance.
 */
@Composable
private fun CameraContent(viewModel: CameraViewModel) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val fixedDensity = Density(density.density, fontScale = 0.85f)

    val uiState = rememberCameraUiState(viewModel)

    CompositionLocalProvider(LocalDensity provides fixedDensity) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (!uiState.uiHidden) {
                LeftToolbar(
                    uiState = uiState,
                    viewModel = viewModel,
                    haptic = haptic,
                )
            }

            CameraPreviewArea(
                uiState = uiState,
                viewModel = viewModel,
                haptic = haptic,
            )
        }
    }
}

/**
 * Data class holding all camera UI state.
 */
private data class CameraUiState(
    val showFlash: Boolean,
    val crosshairPosition: Pair<Float, Float>?,
    val gridEnabled: Boolean,
    val sliderMode: CameraViewModel.SliderMode,
    val exposureMode: CameraViewModel.ExposureMode,
    val exposureValue: Float,
    val isoValue: Int,
    val shutterSpeedNs: Long,
    val isoRange: IntRange,
    val shutterRange: LongRange,
    val isFocusButtonHeld: Boolean,
    val outputFormat: Int,
    val flashEnabled: Boolean,
    val previewEnabled: Boolean,
    val toastMessage: String?,
    val colorStyle: ColorStyle,
    val isCapturing: Boolean,
    val isSaving: Boolean,
    val capturedImageBitmap: android.graphics.Bitmap?,
    val capturedImageIsPortrait: Boolean,
    val isFastMode: Boolean,
    val cameraHidden: Boolean,
    val uiHidden: Boolean,
    val redTextMode: Boolean,
    val isMetering: Boolean,
    val cameraReady: Boolean,
    val profile: LensProfile,
    val profileBanner: String?,
    val cplEnabled: Boolean,
    val calibrating: Boolean,
    val calibrationDiopters: Float,
    val minFocusDiopters: Float,
) {
    val isBusy: Boolean get() = isCapturing || isSaving

    /** Short label for the status panel; "?" marks a fixed-focus profile that hasn't been calibrated. */
    val profileLabel: String
        get() = if (profile.fixedFocus && !profile.calibrated) profile.shortName + "?" else profile.shortName
    val isRawMode: Boolean get() = outputFormat == CameraController.OUTPUT_FORMAT_RAW

    /** Saving with an extra develop pass (anamorphic desqueeze or IRID). */
    val isDeveloping: Boolean
        get() = isSaving && !isRawMode && (profile.isAnamorphic || colorStyle == ColorStyle.IRID)
    val exposureText: String get() = if (exposureValue == 0f) "0.0" else "%+.1f".format(exposureValue)
    val textColor: androidx.compose.ui.graphics.Color
        get() = if (redTextMode) CameraColors.red else CameraColors.onSurface
    val textColorVariant: androidx.compose.ui.graphics.Color
        get() = if (redTextMode) CameraColors.redVariant else CameraColors.onSurfaceVariant
}

/**
 * Collects all camera UI state from the ViewModel.
 */
@Composable
private fun rememberCameraUiState(viewModel: CameraViewModel): CameraUiState {
    val showFlash by viewModel.shutterFlash.collectAsState()
    val crosshairPosition by viewModel.crosshairPosition.collectAsState()
    val gridEnabled by viewModel.gridEnabled.collectAsState()
    val sliderMode by viewModel.sliderMode.collectAsState()
    val exposureMode by viewModel.exposureMode.collectAsState()
    val exposureValue by viewModel.exposureValue.collectAsState()
    val isoValue by viewModel.isoValue.collectAsState()
    val shutterSpeedNs by viewModel.shutterSpeedNs.collectAsState()
    val isoRange by viewModel.isoRange.collectAsState()
    val shutterRange by viewModel.shutterRange.collectAsState()
    val isFocusButtonHeld by viewModel.isFocusButtonHeld.collectAsState()
    val outputFormat by viewModel.outputFormat.collectAsState()
    val flashEnabled by viewModel.flashEnabled.collectAsState()
    val previewEnabled by viewModel.previewEnabled.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val colorStyle by viewModel.colorStyle.collectAsState()
    val isCapturing by viewModel.isCapturing.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val capturedImageBitmap by viewModel.capturedImageBitmap.collectAsState()
    val capturedImageIsPortrait by viewModel.capturedImageIsPortrait.collectAsState()
    val isFastMode by viewModel.isFastMode.collectAsState()
    val cameraHidden by viewModel.cameraHidden.collectAsState()
    val uiHidden by viewModel.uiHidden.collectAsState()
    val redTextMode by viewModel.redTextMode.collectAsState()
    val isMetering by viewModel.isMetering.collectAsState()
    val cameraReady by viewModel.cameraReady.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val activeProfileIndex by viewModel.activeProfileIndex.collectAsState()
    val profileBanner by viewModel.profileBanner.collectAsState()
    val cplEnabled by viewModel.cplEnabled.collectAsState()
    val calibrating by viewModel.calibrating.collectAsState()
    val calibrationDiopters by viewModel.calibrationDiopters.collectAsState()
    val minFocusDiopters by viewModel.minFocusDiopters.collectAsState()

    return CameraUiState(
        showFlash = showFlash,
        crosshairPosition = crosshairPosition,
        gridEnabled = gridEnabled,
        sliderMode = sliderMode,
        exposureMode = exposureMode,
        exposureValue = exposureValue,
        isoValue = isoValue,
        shutterSpeedNs = shutterSpeedNs,
        isoRange = isoRange,
        shutterRange = shutterRange,
        isFocusButtonHeld = isFocusButtonHeld,
        outputFormat = outputFormat,
        flashEnabled = flashEnabled,
        previewEnabled = previewEnabled,
        toastMessage = toastMessage,
        colorStyle = colorStyle,
        isCapturing = isCapturing,
        isSaving = isSaving,
        capturedImageBitmap = capturedImageBitmap,
        capturedImageIsPortrait = capturedImageIsPortrait,
        isFastMode = isFastMode,
        cameraHidden = cameraHidden,
        uiHidden = uiHidden,
        redTextMode = redTextMode,
        isMetering = isMetering,
        cameraReady = cameraReady,
        profile = profiles.getOrElse(activeProfileIndex) { profiles.first() },
        profileBanner = profileBanner,
        cplEnabled = cplEnabled,
        calibrating = calibrating,
        calibrationDiopters = calibrationDiopters,
        minFocusDiopters = minFocusDiopters,
    )
}

/**
 * Left toolbar containing exposure controls and settings buttons.
 */
@Composable
private fun LeftToolbar(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Column(
        modifier =
            Modifier
                .background(CameraColors.background)
                .width(CameraDimens.toolbarWidth)
                .fillMaxHeight()
                .padding(vertical = CameraDimens.toolbarVerticalPadding),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (uiState.exposureMode) {
            CameraViewModel.ExposureMode.AUTO -> {
                AutoExposureControls(
                    exposureText = uiState.exposureText,
                    isActive = uiState.sliderMode == CameraViewModel.SliderMode.EXPOSURE,
                    activeColor = uiState.textColor,
                    inactiveColor = uiState.textColorVariant,
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleExposurePanel()
                    },
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.resetExposureToDefault()
                    },
                )
            }

            CameraViewModel.ExposureMode.MANUAL -> {
                ManualExposureControls(
                    isoValue = uiState.isoValue,
                    shutterSpeedNs = uiState.shutterSpeedNs,
                    sliderMode = uiState.sliderMode,
                    activeColor = uiState.textColor,
                    inactiveColor = uiState.textColorVariant,
                    viewModel = viewModel,
                    haptic = haptic,
                )
            }
        }

        SettingsButtons(
            uiState = uiState,
            viewModel = viewModel,
            haptic = haptic,
        )
    }
}

/**
 * Auto exposure compensation controls.
 */
@Composable
private fun AutoExposureControls(
    exposureText: String,
    isActive: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    inactiveColor: androidx.compose.ui.graphics.Color,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val textColor = if (isActive) activeColor else inactiveColor

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier.pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        Icon(
            painter = painterResource(id = R.drawable.exposure_stroke_rounded),
            contentDescription = "Exposure compensation",
            tint = textColor,
            modifier =
                Modifier
                    .size(CameraDimens.toolbarIconSize)
                    .rotate(90f),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier.rotateVertically(clockwise = true),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = exposureText,
                style = CameraTypography.toolbarText,
                color = textColor,
            )
        }
    }
}

/**
 * Manual exposure controls (ISO and Shutter Speed).
 */
@Composable
private fun ManualExposureControls(
    isoValue: Int,
    shutterSpeedNs: Long,
    sliderMode: CameraViewModel.SliderMode,
    activeColor: androidx.compose.ui.graphics.Color,
    inactiveColor: androidx.compose.ui.graphics.Color,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CameraDimens.toolbarItemSpacing),
    ) {
        Box(
            modifier =
                Modifier
                    .rotateVertically(clockwise = true)
                    .padding(start = 8.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleIsoPanel()
                            },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.resetIsoToDefault()
                            },
                        )
                    },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$isoValue",
                style = CameraTypography.toolbarText,
                color =
                    if (sliderMode == CameraViewModel.SliderMode.ISO) {
                        activeColor
                    } else {
                        inactiveColor
                    },
            )
        }

        Box(
            modifier =
                Modifier
                    .rotateVertically(clockwise = true)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.toggleShutterPanel()
                            },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.resetShutterSpeedToDefault()
                            },
                        )
                    },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = formatShutterSpeed(shutterSpeedNs),
                style = CameraTypography.toolbarText,
                color =
                    if (sliderMode == CameraViewModel.SliderMode.SHUTTER) {
                        activeColor
                    } else {
                        inactiveColor
                    },
            )
        }
    }
}

/**
 * Settings buttons (exposure mode, color mode, format, flash, grid).
 */
@Composable
private fun SettingsButtons(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CameraDimens.toolbarItemSpacing),
    ) {
        ToolbarTextButton(
            text = if (uiState.exposureMode == CameraViewModel.ExposureMode.AUTO) "A" else "M",
            color = uiState.textColor,
            enabled = !uiState.isBusy,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleExposureMode()
            },
        )

        ToolbarTextButton(
            text = if (uiState.isRawMode) "RGB" else uiState.colorStyle.label,
            color = uiState.textColor,
            enabled = !uiState.isBusy,
            alpha = if (uiState.isRawMode) 0.3f else 1f,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleColorMode()
            },
            onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleOis()
            },
            tapEnabled = !uiState.isRawMode,
        )

        if (!BuildConfig.MONOCHROME_MODE) {
            ToolbarTextButton(
                text = viewModel.getFormatName(uiState.outputFormat, fastMode = uiState.isFastMode),
                color = uiState.textColor,
                enabled = !uiState.isBusy,
                onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.toggleOutputFormat()
                },
                onLongPress = {
                    if (viewModel.toggleRedTextMode()) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
            )
        }

        ToolbarIconButton(
            iconRes =
                if (uiState.flashEnabled) {
                    R.drawable.flash_stroke_rounded
                } else {
                    R.drawable.flash_off_stroke_rounded
                },
            contentDescription = "Toggle flash",
            tint = uiState.textColor,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleFlash()
            },
            onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleCameraHidden()
            },
            tapEnabled = !uiState.isFastMode,
        )

        ToolbarIconButton(
            iconRes =
                if (uiState.gridEnabled) {
                    R.drawable.grid_stroke_rounded
                } else {
                    R.drawable.grid_off_stroke_rounded
                },
            contentDescription = "Toggle grid",
            tint = uiState.textColor,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.toggleGrid()
            },
            onLongPress = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.togglePreview()
            },
        )
    }
}

/**
 * Toolbar text button with rotation.
 */
@Composable
private fun ToolbarTextButton(
    text: String,
    color: androidx.compose.ui.graphics.Color = CameraColors.onSurface,
    enabled: Boolean = true,
    alpha: Float = 1f,
    onTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    tapEnabled: Boolean = true,
) {
    Box(
        modifier =
            Modifier
                .rotateVertically(clockwise = true)
                .pointerInput(tapEnabled) {
                    detectTapGestures(
                        onTap = { if (tapEnabled) onTap() },
                        onLongPress = { onLongPress?.invoke() },
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = CameraTypography.toolbarText,
            color = color.copy(alpha = alpha),
        )
    }
}

/**
 * Toolbar icon button with rotation and gesture support.
 */
@Composable
private fun ToolbarIconButton(
    iconRes: Int,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    tapEnabled: Boolean = true,
) {
    Box(
        modifier =
            Modifier
                .rotateVertically(clockwise = true)
                .pointerInput(tapEnabled) {
                    detectTapGestures(
                        onTap = { if (tapEnabled) onTap() },
                        onLongPress = { onLongPress() },
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = contentDescription,
            tint = tint.copy(alpha = if (tapEnabled) 1f else 0.3f),
            modifier = Modifier.size(CameraDimens.toolbarIconSize),
        )
    }
}

/**
 * Camera preview area containing the preview, overlays, and sliders.
 */
@Composable
private fun CameraPreviewArea(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Box(
        modifier =
            Modifier
                .fillMaxHeight()
                .background(CameraColors.background)
                .onSizeChanged { size ->
                    viewModel.setScreenDimensions(size.width.toFloat(), size.height.toFloat())
                },
    ) {
        CameraTextureView(
            uiState = uiState,
            viewModel = viewModel,
            haptic = haptic,
        )

        if (!uiState.showFlash && !uiState.cameraHidden && !uiState.uiHidden) {
            CrosshairOverlay(crosshairPosition = uiState.crosshairPosition)

            if (uiState.isMetering) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    MeterCrosshair()
                }
            }

            if (uiState.gridEnabled) {
                GridOverlay()
            }
        }

        if (!uiState.uiHidden && uiState.calibrating) {
            CalibrationPanel(
                uiState = uiState,
                viewModel = viewModel,
            )
        }

        if (!uiState.uiHidden && !uiState.calibrating) {
            SliderPanel(
                sliderMode = uiState.sliderMode,
                exposureValue = uiState.exposureValue,
                isoValue = uiState.isoValue,
                shutterSpeedNs = uiState.shutterSpeedNs,
                isoRange = uiState.isoRange,
                shutterRange = uiState.shutterRange,
                viewModel = viewModel,
            )
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            StatusPanel(
                uiState = uiState,
                viewModel = viewModel,
                haptic = haptic,
                showStatusText = !uiState.uiHidden,
            )
        }

        ProfileBanner(
            text = uiState.profileBanner,
            color = uiState.textColor,
            onTimeout = { viewModel.clearProfileBanner() },
        )

        ShutterFlashEffect(
            showFlash = uiState.showFlash,
            haptic = haptic,
            onFlashComplete = { viewModel.resetShutterFlash() },
        )

        if (uiState.previewEnabled && !uiState.uiHidden) {
            CapturedImagePreview(
                bitmap = uiState.capturedImageBitmap,
                isPortrait = uiState.capturedImageIsPortrait,
                onPreviewTimeout = { viewModel.clearCapturedImageUri() },
            )
        }

        if (!uiState.uiHidden) {
            CrosshairAutoHide(
                crosshairPosition = uiState.crosshairPosition,
                isFocusButtonHeld = uiState.isFocusButtonHeld,
                onHide = { viewModel.hideCrosshair() },
            )
        }
    }
}

/**
 * Camera preview TextureView with lifecycle handling.
 */
@Composable
private fun CameraTextureView(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> {
                        viewModel.onPause()
                    }

                    Lifecycle.Event.ON_RESUME -> {
                        textureViewRef?.let { viewModel.onResume(it) }
                    }

                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }

    AndroidView(
        factory = { ctx ->
            viewModel.createPreviewView(ctx).also { tv ->
                textureViewRef = tv
                // ON_RESUME may have fired before this view existed; bind now in that case.
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    viewModel.onResume(tv)
                }
            }
        },
        modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (uiState.showFlash || uiState.cameraHidden || uiState.uiHidden) 0f else 1f }
                .pointerInput(uiState.cameraHidden, uiState.uiHidden) {
                    if (!uiState.cameraHidden && !uiState.uiHidden) {
                        detectTapGestures { offset ->
                            viewModel.onTapToFocus(
                                offset.x,
                                offset.y,
                                size.width.toFloat(),
                                size.height.toFloat(),
                            )
                        }
                    }
                }.pointerInput(uiState.uiHidden, uiState.calibrating) {
                    // Swipe across the viewfinder to change lens profiles. The UI is drawn for
                    // holding the phone sideways (right edge up), so the user's left/right is
                    // this portrait view's up/down: finger toward the top = swipe left = next.
                    if (!uiState.uiHidden && !uiState.calibrating) {
                        var totalDrag = 0f
                        detectVerticalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onDragEnd = {
                                when {
                                    totalDrag < -swipeThresholdPx -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.nextProfile()
                                    }

                                    totalDrag > swipeThresholdPx -> {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.previousProfile()
                                    }
                                }
                                totalDrag = 0f
                            },
                            onDragCancel = { totalDrag = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                totalDrag += dragAmount
                            },
                        )
                    }
                },
    )
}

/**
 * Crosshair focus indicator overlay.
 */
@Composable
private fun CrosshairOverlay(crosshairPosition: Pair<Float, Float>?) {
    crosshairPosition?.let { (x, y) ->
        val density = LocalDensity.current
        val crosshairSizePx = with(density) { CameraDimens.crosshairSize.toPx() }

        Crosshair(
            modifier =
                Modifier.offset(
                    x = with(density) { (x - crosshairSizePx / 2f).toDp() },
                    y = with(density) { (y - crosshairSizePx / 2f).toDp() },
                ),
        )
    }
}

/**
 * Slider panel for exposure, ISO, or shutter speed adjustment.
 */
@Composable
private fun SliderPanel(
    sliderMode: CameraViewModel.SliderMode,
    exposureValue: Float,
    isoValue: Int,
    shutterSpeedNs: Long,
    isoRange: IntRange,
    shutterRange: LongRange,
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier,
) {
    val sliderModifier =
        modifier
            .fillMaxWidth()
            .height(CameraDimens.sliderHeight)
            .padding(
                start = CameraDimens.sliderHorizontalPadding,
                end = CameraDimens.sliderHorizontalPadding + CameraDimens.statusPanelWidth,
                top = CameraDimens.sliderVerticalPadding,
                bottom = CameraDimens.sliderVerticalPadding,
            )

    when (sliderMode) {
        CameraViewModel.SliderMode.EXPOSURE -> {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                ExposureSlider(
                    value = exposureValue,
                    onValueChange = { viewModel.setExposureValue(it) },
                    modifier = sliderModifier,
                )
            }
        }

        CameraViewModel.SliderMode.ISO -> {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                IsoSlider(
                    value = isoValue,
                    onValueChange = { viewModel.setIsoValue(it) },
                    isoRange = isoRange,
                    modifier = sliderModifier,
                )
            }
        }

        CameraViewModel.SliderMode.SHUTTER -> {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                ShutterSpeedSlider(
                    value = shutterSpeedNs,
                    onValueChange = { viewModel.setShutterSpeed(it) },
                    shutterRange = shutterRange,
                    modifier = sliderModifier,
                )
            }
        }

        CameraViewModel.SliderMode.NONE -> { /* No slider shown */ }
    }
}

/**
 * Right status panel showing toast messages and capture status.
 */
@Composable
private fun StatusPanel(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    modifier: Modifier = Modifier,
    showStatusText: Boolean = true,
) {
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .width(CameraDimens.statusPanelWidth)
                .padding(vertical = CameraDimens.statusPanelVerticalPadding),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            uiState.toastMessage?.let { message ->
                Text(
                    text = message,
                    color = uiState.textColor,
                    style = CameraTypography.toolbarText,
                    modifier = Modifier.rotateVertically(clockwise = true),
                )

                LaunchedEffect(message) {
                    delay(CameraTiming.TOAST_DISPLAY_DURATION_MS)
                    viewModel.clearToastMessage()
                }
            }
        }

        if (showStatusText && uiState.calibrating) {
            CalibrationButtons(uiState = uiState, viewModel = viewModel, haptic = haptic)
        } else if (showStatusText) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CameraDimens.toolbarItemSpacing),
            ) {
                // Tap: next lens. (Long-press is reserved for field notes later.)
                ToolbarTextButton(
                    text = uiState.profileLabel,
                    color = uiState.textColor,
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.nextProfile()
                    },
                )

                ToolbarTextButton(
                    text = "CPL",
                    color = uiState.textColor,
                    alpha = if (uiState.cplEnabled) 1f else 0.3f,
                    onTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleCpl()
                    },
                )
            }
        }

        if (showStatusText) {
            Text(
                text =
                    when {
                        !uiState.cameraReady -> "WAIT"
                        uiState.calibrating -> LensProfiles.formatDistance(uiState.calibrationDiopters)
                        uiState.isMetering -> "METERING"
                        uiState.isCapturing -> "HOLD"
                        uiState.isDeveloping -> "DEVELOPING"
                        uiState.isSaving -> "SAVING"
                        else -> "READY"
                    },
                color = uiState.textColor,
                style = CameraTypography.toolbarText,
                modifier =
                    Modifier
                        .rotateVertically(clockwise = true)
                        .pointerInput(uiState.calibrating) {
                            // Deliberately tucked away: hold the status word (READY) for 2 seconds
                            // to calibrate the current lens, so a dialed-in lens stays dialed in.
                            if (!uiState.calibrating) {
                                awaitEachGesture {
                                    awaitFirstDown()
                                    val released =
                                        withTimeoutOrNull(CameraTiming.CALIBRATION_HOLD_MS) {
                                            waitForUpOrCancellation()
                                        }
                                    if (released == null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.startCalibration()
                                    }
                                }
                            }
                        },
            )
        }
    }
}

/**
 * SAVE / AF / EXIT controls shown in the status panel while calibrating.
 */
@Composable
private fun CalibrationButtons(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CameraDimens.toolbarItemSpacing),
    ) {
        ToolbarTextButton(
            text = "SAVE",
            color = uiState.textColor,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.saveCalibration()
            },
        )
        ToolbarTextButton(
            text = "AF",
            color = uiState.textColor,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.setActiveProfileAutofocus()
            },
        )
        ToolbarTextButton(
            text = "EXIT",
            color = uiState.textColorVariant,
            onTap = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.cancelCalibration()
            },
        )
    }
}

/**
 * Focus calibration: the viewfinder is magnified and this slider moves the lens directly.
 * The slider is squared so the useful range near infinity gets most of the travel.
 */
@Composable
private fun CalibrationPanel(
    uiState: CameraUiState,
    viewModel: CameraViewModel,
) {
    val maxDiopters = uiState.minFocusDiopters.coerceAtLeast(0.1f)
    val fraction = kotlin.math.sqrt((uiState.calibrationDiopters / maxDiopters).coerceIn(0f, 1f))

    fun dioptersAt(
        x: Float,
        width: Float,
    ): Float {
        val f = (x / width).coerceIn(0f, 1f)
        return f * f * maxDiopters
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Canvas(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(CameraDimens.sliderHeight)
                        .padding(
                            start = CameraDimens.sliderHorizontalPadding,
                            end = CameraDimens.sliderHorizontalPadding + CameraDimens.statusPanelWidth,
                            top = CameraDimens.sliderVerticalPadding,
                            bottom = CameraDimens.sliderVerticalPadding,
                        ).pointerInput(maxDiopters) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                viewModel.setCalibrationDiopters(dioptersAt(change.position.x, size.width.toFloat()))
                            }
                        }.pointerInput(maxDiopters) {
                            detectTapGestures { offset ->
                                viewModel.setCalibrationDiopters(dioptersAt(offset.x, size.width.toFloat()))
                            }
                        },
            ) {
                val centerY = size.height / 2f
                drawLine(
                    color = CameraColors.overlay,
                    start = Offset(0f, centerY),
                    end = Offset(size.width, centerY),
                    strokeWidth = CameraDimens.sliderTrackStrokeWidth,
                )
                val thumbX = fraction * size.width
                drawLine(
                    color = CameraColors.onSurface,
                    start = Offset(thumbX, 0f),
                    end = Offset(thumbX, size.height),
                    strokeWidth = CameraDimens.sliderThumbStrokeWidth,
                )
            }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(bottom = CameraDimens.previewBottomPadding),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                text = uiState.profile.name.uppercase(),
                color = uiState.textColor,
                style = CameraTypography.toolbarText,
                modifier = Modifier.rotateVertically(clockwise = true),
            )
        }
    }
}

/**
 * Big lens name that flashes in the middle of the viewfinder after switching profiles.
 */
@Composable
private fun ProfileBanner(
    text: String?,
    color: androidx.compose.ui.graphics.Color,
    onTimeout: () -> Unit,
) {
    // Keep the last name around so it can fade out after the banner is cleared.
    var lastText by remember { mutableStateOf("") }
    val shownText = text ?: lastText
    val alpha by animateFloatAsState(
        targetValue = if (text != null) 1f else 0f,
        label = "profileBannerAlpha",
    )

    if (alpha > 0f) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = shownText.uppercase(),
                color = color,
                style = CameraTypography.toolbarText.copy(fontSize = 44.sp),
                modifier =
                    Modifier
                        .alpha(alpha)
                        .rotateVertically(clockwise = true),
            )
        }
    }

    LaunchedEffect(text) {
        if (text != null) {
            lastText = text
            delay(CameraTiming.PROFILE_BANNER_DURATION_MS)
            onTimeout()
        }
    }
}

/**
 * Shutter flash visual effect.
 */
@Composable
private fun ShutterFlashEffect(
    showFlash: Boolean,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onFlashComplete: () -> Unit,
) {
    LaunchedEffect(showFlash) {
        if (showFlash) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(CameraTiming.SHUTTER_FLASH_DURATION_MS)
            onFlashComplete()
        }
    }
}

/**
 * Captured image preview thumbnail.
 */
@Composable
private fun CapturedImagePreview(
    bitmap: android.graphics.Bitmap?,
    isPortrait: Boolean,
    onPreviewTimeout: () -> Unit,
) {
    bitmap?.let {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(bottom = CameraDimens.previewBottomPadding),
            contentAlignment = Alignment.BottomStart,
        ) {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Captured photo",
                modifier =
                    Modifier
                        .size(CameraDimens.previewThumbnailSize)
                        .then(if (!isPortrait) Modifier.rotate(90f) else Modifier),
                contentScale = ContentScale.Fit,
            )
        }

        LaunchedEffect(bitmap) {
            delay(CameraTiming.PREVIEW_DISPLAY_DURATION_MS)
            onPreviewTimeout()
        }
    }
}

/**
 * Auto-hide crosshair after timeout.
 */
@Composable
private fun CrosshairAutoHide(
    crosshairPosition: Pair<Float, Float>?,
    isFocusButtonHeld: Boolean,
    onHide: () -> Unit,
) {
    LaunchedEffect(crosshairPosition, isFocusButtonHeld) {
        if (crosshairPosition != null && !isFocusButtonHeld) {
            delay(CameraTiming.CROSSHAIR_HIDE_DELAY_MS)
            onHide()
        }
    }
}
