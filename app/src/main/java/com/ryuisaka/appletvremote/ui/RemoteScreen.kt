package com.ryuisaka.appletvremote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryuisaka.appletvremote.protocol.DiscoveredAppleTv
import com.ryuisaka.appletvremote.protocol.HidCommand
import com.ryuisaka.appletvremote.protocol.PresetApps
import com.ryuisaka.appletvremote.protocol.TouchpadMode
import com.ryuisaka.appletvremote.protocol.TvAppInfo
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

private val BgDark = Color(0xFF0E1015)
private val SurfaceCard = Color(0xFF181C26)
private val SurfaceButton = Color(0xFF222736)
private val SurfaceButtonPressed = Color(0xFF333B52)
private val BorderSubtle = Color(0xFF2D3448)
private val AccentBlue = Color(0xFF3B82F6)
private val AccentGreen = Color(0xFF10B981)
private val TextPrimary = Color(0xFFF1F5F9)
private val TextSecondary = Color(0xFF94A3B8)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun RemoteScreen(viewModel: RemoteViewModel) {
    val state by viewModel.uiState.collectAsState()
    val view = LocalView.current

    fun tickHaptic() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun heavyHaptic() {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF131722), BgDark, Color(0xFF090B0E))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Header Bar (Device picker + Wake/Sleep + Apps Drawer)
            TopConnectionHeader(
                state = state,
                onOpenDevicePicker = {
                    tickHaptic()
                    viewModel.setShowDeviceSheet(true)
                },
                onOpenAppsDrawer = {
                    tickHaptic()
                    viewModel.setShowAppsSheet(true)
                },
                onPowerClick = {
                    tickHaptic()
                    viewModel.togglePower(longPressSleep = false)
                },
                onPowerLongClick = {
                    heavyHaptic()
                    viewModel.togglePower(longPressSleep = true)
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 2. Quick App Shortcuts Strip (앱 바로가기)
            AppShortcutStrip(
                apps = state.quickShortcutApps,
                onLaunchApp = { app ->
                    tickHaptic()
                    viewModel.launchApp(app)
                },
                onOpenAllApps = {
                    tickHaptic()
                    viewModel.setShowAppsSheet(true)
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Mode Selector + Main Siri Touchpad / D-Pad Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                TouchpadModeToggle(
                    currentMode = state.touchpadMode,
                    onSelectMode = { mode ->
                        tickHaptic()
                        viewModel.setTouchpadMode(mode)
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    when (state.touchpadMode) {
                        TouchpadMode.SWIPE_STEP, TouchpadMode.FLUID_TRACKPAD -> {
                            GlassTouchpadSurface(
                                mode = state.touchpadMode,
                                onStepCommand = { cmd ->
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.sendButton(cmd)
                                },
                                onTapSelect = {
                                    tickHaptic()
                                    viewModel.sendButton(HidCommand.Select)
                                },
                                onLongPressSelect = {
                                    heavyHaptic()
                                    viewModel.sendButtonLongPress(HidCommand.Select)
                                },
                                onFluidTouch = { nx, ny, phase ->
                                    viewModel.sendFluidTouch(nx, ny, phase)
                                }
                            )
                        }
                        TouchpadMode.DPAD -> {
                            CircularDpadSurface(
                                onCommandClick = { cmd ->
                                    tickHaptic()
                                    viewModel.sendButton(cmd)
                                },
                                onCommandLongClick = { cmd ->
                                    heavyHaptic()
                                    viewModel.sendButtonLongPress(cmd)
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 4. Primary Navigation Row: Back (Menu) / TV Home (Long press = Control Center)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                RemoteActionPill(
                    modifier = Modifier.weight(1f),
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "뒤로",
                    subLabel = "길게: 홈",
                    onClick = {
                        tickHaptic()
                        viewModel.sendButton(HidCommand.Menu)
                    },
                    onLongClick = {
                        heavyHaptic()
                        viewModel.sendButton(HidCommand.Home)
                    }
                )
                RemoteActionPill(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Tv,
                    label = "홈 / TV",
                    subLabel = "길게: 제어센터",
                    onClick = {
                        tickHaptic()
                        viewModel.sendButton(HidCommand.Home)
                    },
                    onLongClick = {
                        heavyHaptic()
                        viewModel.sendButtonLongPress(HidCommand.Home, holdMs = 950L)
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 5. Lower Control Cluster: Volume Rocker | Media & Seek | Channel Rocker (B tv!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Volume Rocker
                VerticalRocker(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    topIcon = Icons.Rounded.Add,
                    bottomIcon = Icons.Rounded.Remove,
                    centerLabel = "볼륨",
                    onTopClick = {
                        tickHaptic()
                        viewModel.sendButton(HidCommand.VolumeUp)
                    },
                    onBottomClick = {
                        tickHaptic()
                        viewModel.sendButton(HidCommand.VolumeDown)
                    }
                )

                // Center Media Column: Play/Pause + -10s/+10s + Siri/Search
                Column(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RoundControlButton(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            icon = Icons.Rounded.Replay10,
                            contentDesc = "10초 뒤로",
                            onClick = {
                                tickHaptic()
                                viewModel.skipSeconds(-10.0)
                            }
                        )
                        RoundControlButton(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            icon = Icons.Rounded.Forward10,
                            contentDesc = "10초 앞으로",
                            onClick = {
                                tickHaptic()
                                viewModel.skipSeconds(10.0)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1.1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RoundControlButton(
                            modifier = Modifier
                                .weight(1.3f)
                                .fillMaxHeight(),
                            icon = Icons.Rounded.PlayArrow,
                            label = "재생/일시정지",
                            onClick = {
                                tickHaptic()
                                viewModel.sendButton(HidCommand.PlayPause)
                            }
                        )
                        RoundControlButton(
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxHeight(),
                            icon = Icons.Rounded.Mic,
                            contentDesc = "검색 / Siri",
                            onClick = {
                                tickHaptic()
                                viewModel.sendButton(HidCommand.Siri)
                            },
                            onLongClick = {
                                heavyHaptic()
                                viewModel.sendButtonLongPress(HidCommand.Siri, 900L)
                            }
                        )
                    }
                }

                // Channel Rocker (for SKB B tv live channels!)
                VerticalRocker(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    topIcon = Icons.Rounded.KeyboardArrowUp,
                    bottomIcon = Icons.Rounded.KeyboardArrowDown,
                    centerLabel = "채널",
                    onTopClick = {
                        tickHaptic()
                        viewModel.sendButton(HidCommand.ChannelIncrement)
                    },
                    onBottomClick = {
                        tickHaptic()
                        viewModel.sendButton(HidCommand.ChannelDecrement)
                    }
                )
            }
        }

        // Error Banner Snackbar
        state.errorMessage?.let { errMsg ->
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                action = {
                    TextButton(onClick = { viewModel.dismissError() }) {
                        Text("닫기", color = Color.White)
                    }
                },
                containerColor = Color(0xFFB91C1C),
                contentColor = Color.White
            ) {
                Text(text = errMsg, fontSize = 13.sp)
            }
        }
    }

    // PIN Pairing Dialog
    if (state.connectionState == ConnectionState.PAIRING_PIN_REQUIRED ||
        state.connectionState == ConnectionState.VERIFYING_PIN
    ) {
        PinPairingDialog(
            isVerifying = state.connectionState == ConnectionState.VERIFYING_PIN,
            deviceName = state.selectedDevice?.name ?: "Apple TV",
            onSubmitPin = { pin -> viewModel.submitPairingPin(pin) },
            onCancel = { viewModel.cancelPairing() }
        )
    }

    // Device Picker & Manual IP Bottom Sheet
    if (state.showDeviceSheet) {
        DevicePickerSheet(
            state = state,
            onDismiss = { viewModel.setShowDeviceSheet(false) },
            onSelectDevice = { dev, forcePair -> viewModel.connectToDevice(dev, forcePair) },
            onConnectManual = { ip, port -> viewModel.connectManualIp(ip, port) },
            onRefreshDiscovery = { viewModel.startDiscovery() },
            onWakeClick = { viewModel.wakeAppleTv() },
            onToggleHwVolume = { viewModel.toggleHardwareVolumeKeys() }
        )
    }

    // Full Installed Apps Launcher Bottom Sheet
    if (state.showAppsSheet) {
        AppsLauncherSheet(
            state = state,
            onDismiss = { viewModel.setShowAppsSheet(false) },
            onLaunchApp = { app ->
                tickHaptic()
                viewModel.launchApp(app)
            },
            onTogglePin = { bundleId ->
                tickHaptic()
                viewModel.togglePinApp(bundleId)
            },
            onRefreshApps = { viewModel.refreshInstalledApps() }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopConnectionHeader(
    state: RemoteUiState,
    onOpenDevicePicker: () -> Unit,
    onOpenAppsDrawer: () -> Unit,
    onPowerClick: () -> Unit,
    onPowerLongClick: () -> Unit
) {
    val isConnected = state.connectionState == ConnectionState.CONNECTED
    val isConnecting = state.connectionState == ConnectionState.CONNECTING ||
        state.connectionState == ConnectionState.VERIFYING_PIN
    val dotColor by animateColorAsState(
        targetValue = when {
            isConnected -> AccentGreen
            isConnecting -> Color(0xFFF59E0B)
            else -> Color(0xFF64748B)
        },
        label = "statusDot"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Device Connection Chip
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .clickable { onOpenDevicePicker() },
            color = SurfaceCard,
            border = BorderStroke(1.dp, if (isConnected) AccentGreen.copy(alpha = 0.4f) else BorderSubtle),
            shape = RoundedCornerShape(23.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.selectedDevice?.name ?: "Apple TV 연결하기",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.statusMessage,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = AccentBlue
                    )
                } else {
                    Icon(
                        imageVector = if (isConnected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = "기기 변경",
                        tint = if (isConnected) AccentGreen else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // All Apps Button
        Surface(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .clickable { onOpenAppsDrawer() },
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle),
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = "전체 앱 바로가기",
                    tint = AccentBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Power (Wake / Sleep) Button
        Surface(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = onPowerClick,
                    onLongClick = onPowerLongClick
                ),
            color = SurfaceCard,
            border = BorderStroke(1.dp, BorderSubtle),
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = "전원",
                    tint = Color(0xFFF87171),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun AppShortcutStrip(
    apps: List<TvAppInfo>,
    onLaunchApp: (TvAppInfo) -> Unit,
    onOpenAllApps: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "앱 바로가기",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "전체 앱 / 편집 ›",
                color = AccentBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onOpenAllApps() }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(apps, key = { it.bundleId }) { app ->
                val accent = Color(PresetApps.accentColorFor(app.bundleId, app.name))
                Surface(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onLaunchApp(app) },
                    color = SurfaceCard,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Text(
                            text = app.name,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TouchpadModeToggle(
    currentMode: TouchpadMode,
    onSelectMode: (TouchpadMode) -> Unit
) {
    val items = listOf(
        TouchpadMode.SWIPE_STEP to "터치패드(스텝)",
        TouchpadMode.FLUID_TRACKPAD to "트랙패드(연속)",
        TouchpadMode.DPAD to "십자키"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
        color = SurfaceCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for ((mode, title) in items) {
                val selected = mode == currentMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(15.dp))
                        .background(if (selected) SurfaceButtonPressed else Color.Transparent)
                        .clickable { onSelectMode(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (selected) TextPrimary else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassTouchpadSurface(
    mode: TouchpadMode,
    onStepCommand: (HidCommand) -> Unit,
    onTapSelect: () -> Unit,
    onLongPressSelect: () -> Unit,
    onFluidTouch: (Int, Int, Int) -> Unit
) {
    var padSize by remember { mutableStateOf(IntSize(1, 1)) }
    var touchPosition by remember { mutableStateOf<Offset?>(null) }

    val currentMode by rememberUpdatedState(mode)
    val stepCallback by rememberUpdatedState(onStepCommand)
    val tapCallback by rememberUpdatedState(onTapSelect)
    val longPressCallback by rememberUpdatedState(onLongPressSelect)
    val fluidCallback by rememberUpdatedState(onFluidTouch)

    val shape = RoundedCornerShape(32.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF23293A), Color(0xFF171B26), Color(0xFF131620))
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF475569).copy(alpha = 0.6f), BorderSubtle)
                ),
                shape = shape
            )
            .onSizeChanged { padSize = it }
            .pointerInput(Unit) {
                val tapSlopPx = 24.dp.toPx()
                val stepDistancePx = 42.dp.toPx()

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val downTime = System.currentTimeMillis()
                    touchPosition = startPos

                    var accumX = 0f
                    var accumY = 0f
                    var totalMoved = 0f
                    var longPressTriggered = false

                    val width = padSize.width.coerceAtLeast(1)
                    val height = padSize.height.coerceAtLeast(1)

                    if (currentMode == TouchpadMode.FLUID_TRACKPAD) {
                        val nx = ((startPos.x / width) * 1000f).toInt()
                        val ny = ((startPos.y / height) * 1000f).toInt()
                        fluidCallback(nx, ny, 1)
                    }

                    var lastPos = startPos
                    while (true) {
                        val event = withTimeoutOrNull(40L) {
                            awaitPointerEvent()
                        }

                        val now = System.currentTimeMillis()
                        if (event == null) {
                            // Check long press while finger stays still
                            if (!longPressTriggered && totalMoved < tapSlopPx && now - downTime >= 560L) {
                                longPressTriggered = true
                                longPressCallback()
                            }
                            continue
                        }

                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            val endPos = change?.position ?: lastPos
                            if (currentMode == TouchpadMode.FLUID_TRACKPAD) {
                                val nx = ((endPos.x / width) * 1000f).toInt()
                                val ny = ((endPos.y / height) * 1000f).toInt()
                                fluidCallback(nx, ny, 4)
                            }
                            if (!longPressTriggered && totalMoved < tapSlopPx && (now - downTime) < 500L) {
                                tapCallback()
                            }
                            touchPosition = null
                            break
                        }

                        val pos = change.position
                        val dx = pos.x - lastPos.x
                        val dy = pos.y - lastPos.y
                        lastPos = pos
                        touchPosition = pos
                        totalMoved += hypot(dx, dy)
                        change.consume()

                        if (currentMode == TouchpadMode.SWIPE_STEP) {
                            accumX += dx
                            accumY += dy
                            if (abs(accumX) >= stepDistancePx || abs(accumY) >= stepDistancePx) {
                                if (abs(accumX) > abs(accumY)) {
                                    if (accumX > 0) stepCallback(HidCommand.Right)
                                    else stepCallback(HidCommand.Left)
                                    accumX = 0f
                                    accumY *= 0.35f
                                } else {
                                    if (accumY > 0) stepCallback(HidCommand.Down)
                                    else stepCallback(HidCommand.Up)
                                    accumY = 0f
                                    accumX *= 0.35f
                                }
                            }
                        } else if (currentMode == TouchpadMode.FLUID_TRACKPAD) {
                            val nx = ((pos.x / width) * 1000f).toInt()
                            val ny = ((pos.y / height) * 1000f).toInt()
                            fluidCallback(nx, ny, 3)
                        }
                    }
                }
            }
    ) {
        // Subtle tactile dots and glow indicator
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = Color.White.copy(alpha = 0.05f),
                radius = 5.dp.toPx(),
                center = center
            )

            touchPosition?.let { pos ->
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentBlue.copy(alpha = 0.40f), Color.Transparent),
                        center = pos,
                        radius = 58.dp.toPx()
                    ),
                    radius = 58.dp.toPx(),
                    center = pos
                )
                drawCircle(
                    color = AccentBlue.copy(alpha = 0.85f),
                    radius = 12.dp.toPx(),
                    center = pos
                )
            }
        }

        // Subtle directional edge indicators
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .size(20.dp)
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
                .size(20.dp)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .size(20.dp)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(20.dp)
        )

        Text(
            text = "탭: 선택(OK)  ·  길게 누르기: 옵션 메뉴  ·  드래그: 이동",
            color = TextSecondary.copy(alpha = 0.55f),
            fontSize = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CircularDpadSurface(
    onCommandClick: (HidCommand) -> Unit,
    onCommandLongClick: (HidCommand) -> Unit
) {
    Box(
        modifier = Modifier
            .size(255.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF242B3D), Color(0xFF181D29))
                )
            )
            .border(2.dp, BorderSubtle, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        // Up
        RepeatableDirectionButton(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .size(68.dp),
            icon = Icons.Rounded.KeyboardArrowUp,
            desc = "위",
            onStep = { onCommandClick(HidCommand.Up) }
        )
        // Down
        RepeatableDirectionButton(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .size(68.dp),
            icon = Icons.Rounded.KeyboardArrowDown,
            desc = "아래",
            onStep = { onCommandClick(HidCommand.Down) }
        )
        // Left
        RepeatableDirectionButton(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
                .size(68.dp),
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            desc = "왼쪽",
            onStep = { onCommandClick(HidCommand.Left) }
        )
        // Right
        RepeatableDirectionButton(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(68.dp),
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            desc = "오른쪽",
            onStep = { onCommandClick(HidCommand.Right) }
        )

        // Center OK Button
        Surface(
            modifier = Modifier
                .size(94.dp)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = { onCommandClick(HidCommand.Select) },
                    onLongClick = { onCommandLongClick(HidCommand.Select) }
                ),
            color = SurfaceButtonPressed,
            border = BorderStroke(1.5.dp, Color(0xFF475569)),
            shape = CircleShape
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "확인",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun RepeatableDirectionButton(
    modifier: Modifier,
    icon: ImageVector,
    desc: String,
    onStep: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val currentOnStep by rememberUpdatedState(onStep)

    LaunchedEffect(isPressed) {
        if (isPressed) {
            currentOnStep()
            delay(380L)
            while (isPressed) {
                currentOnStep()
                delay(125L)
            }
        }
    }

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (isPressed) SurfaceButtonPressed else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = TextPrimary,
            modifier = Modifier.size(34.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemoteActionPill(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    subLabel: String? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        color = SurfaceButton,
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (subLabel != null) {
                    Text(
                        text = subLabel,
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun VerticalRocker(
    modifier: Modifier,
    topIcon: ImageVector,
    bottomIcon: ImageVector,
    centerLabel: String,
    onTopClick: () -> Unit,
    onBottomClick: () -> Unit
) {
    Surface(
        modifier = modifier,
        color = SurfaceButton,
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(26.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            RepeatableDirectionButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                icon = topIcon,
                desc = "$centerLabel 올리기",
                onStep = onTopClick
            )
            Text(
                text = centerLabel,
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            RepeatableDirectionButton(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                icon = bottomIcon,
                desc = "$centerLabel 내리기",
                onStep = onBottomClick
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RoundControlButton(
    modifier: Modifier,
    icon: ImageVector,
    label: String? = null,
    contentDesc: String? = label,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        color = SurfaceButton,
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = TextPrimary,
                modifier = Modifier.size(24.dp)
            )
            if (label != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = label,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PinPairingDialog(
    isVerifying: Boolean,
    deviceName: String,
    onSubmitPin: (String) -> Unit,
    onCancel: () -> Unit
) {
    var pin by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onCancel() },
        containerColor = SurfaceCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text("$deviceName 페어링", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "TV 화면에 나타난 4자리 인증 번호를 입력해 주세요.",
                    fontSize = 14.sp,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(4)
                        pin = digits
                        if (digits.length == 4 && !isVerifying) {
                            onSubmitPin(digits)
                        }
                    },
                    enabled = !isVerifying,
                    singleLine = true,
                    placeholder = { Text("0000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (isVerifying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("암호화 키 교환 및 인증 중...", fontSize = 13.sp, color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitPin(pin) },
                enabled = pin.length == 4 && !isVerifying,
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
            ) {
                Text("연결")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, enabled = !isVerifying) {
                Text("취소", color = TextSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicePickerSheet(
    state: RemoteUiState,
    onDismiss: () -> Unit,
    onSelectDevice: (DiscoveredAppleTv, Boolean) -> Unit,
    onConnectManual: (String, String) -> Unit,
    onRefreshDiscovery: () -> Unit,
    onWakeClick: () -> Unit,
    onToggleHwVolume: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showManualInput by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf(state.selectedDevice?.host ?: "192.168.55.") }
    var manualPort by remember { mutableStateOf(state.selectedDevice?.port?.toString() ?: "49152") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Apple TV 연결 및 설정", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onRefreshDiscovery) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "다시 검색", tint = AccentBlue)
                }
            }

            if (state.discoveredDevices.isEmpty()) {
                Surface(
                    color = SurfaceButton,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = "같은 Wi-Fi(192.168.55.x)에서 Apple TV를 검색하고 있습니다...",
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                state.discoveredDevices.forEach { device ->
                    val isCurrent = state.selectedDevice?.id == device.id &&
                        state.connectionState == ConnectionState.CONNECTED
                    Surface(
                        color = SurfaceButton,
                        border = BorderStroke(
                            1.dp,
                            if (isCurrent) AccentGreen else BorderSubtle
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDevice(device, false) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(
                                    "${device.host}:${device.port}${device.model?.let { " · $it" } ?: ""}",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { onSelectDevice(device, true) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("재페어링", fontSize = 12.sp, color = TextSecondary)
                                }
                                Button(
                                    onClick = { onSelectDevice(device, false) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isCurrent) AccentGreen else AccentBlue
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(if (isCurrent) "연결됨" else "연결", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Manual IP Fallback
            TextButton(onClick = { showManualInput = !showManualInput }) {
                Text(
                    if (showManualInput) "수동 IP 입력 접기" else "기기 검색이 안 될 때 IP 직접 입력",
                    color = AccentBlue,
                    fontSize = 13.sp
                )
            }

            if (showManualInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = manualIp,
                        onValueChange = { manualIp = it },
                        label = { Text("IP 주소") },
                        singleLine = true,
                        modifier = Modifier.weight(1.6f)
                    )
                    OutlinedTextField(
                        value = manualPort,
                        onValueChange = { manualPort = it },
                        label = { Text("포트") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onConnectManual(manualIp, manualPort) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Text("연결")
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle)

            // Hardware Volume Keys Option & Wake Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("휴대폰 측면 볼륨 버튼으로 TV 볼륨 조절", fontSize = 14.sp)
                    Text("앱 화면이 켜져 있을 때 물리 볼륨키 연동", fontSize = 11.sp, color = TextSecondary)
                }
                Switch(
                    checked = state.useHardwareVolumeKeys,
                    onCheckedChange = { onToggleHwVolume() }
                )
            }

            if (state.connectionState == ConnectionState.CONNECTED) {
                OutlinedButton(
                    onClick = {
                        onWakeClick()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Apple TV 화면 깨우기 전송", color = TextPrimary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppsLauncherSheet(
    state: RemoteUiState,
    onDismiss: () -> Unit,
    onLaunchApp: (TvAppInfo) -> Unit,
    onTogglePin: (String) -> Unit,
    onRefreshApps: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val allApps = state.allAvailableApps

    val filtered = remember(allApps, query, state.pinnedBundleIds) {
        allApps.filter {
            query.isBlank() ||
                it.name.contains(query, ignoreCase = true) ||
                it.bundleId.contains(query, ignoreCase = true)
        }.sortedWith(
            compareByDescending<TvAppInfo> { state.pinnedBundleIds.contains(it.bundleId) }
                .thenBy { it.name.lowercase() }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceCard,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("앱 바로가기 런처", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (state.installedApps.isNotEmpty())
                            "설치된 앱 ${state.installedApps.size}개 · ★ 별표를 눌러 상단 고정"
                        else
                            "Apple TV 연결 후 새로고침하면 설치된 전체 앱 목록을 불러옵니다",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onRefreshApps) {
                    if (state.isLoadingApps) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "새로고침", tint = AccentBlue)
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                placeholder = { Text("앱 이름 검색 (예: B tv, YouTube, Netflix)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedBorderColor = AccentBlue,
                    unfocusedBorderColor = BorderSubtle
                ),
                modifier = Modifier.fillMaxWidth()
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filtered, key = { it.bundleId }) { app ->
                    val isPinned = state.pinnedBundleIds.contains(app.bundleId)
                    val accent = Color(PresetApps.accentColorFor(app.bundleId, app.name))
                    Surface(
                        color = SurfaceButton,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onLaunchApp(app) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(accent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = app.name.take(2).uppercase(),
                                        color = accent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.name,
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.bundleId,
                                        color = TextSecondary,
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onTogglePin(app.bundleId) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "즐겨찾기 고정",
                                    tint = if (isPinned) Color(0xFFFBBF24) else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
