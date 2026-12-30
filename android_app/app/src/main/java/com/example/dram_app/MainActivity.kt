package com.example.dram_app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dram_app.ui.components.BleManagerDialog
import com.example.dram_app.ui.components.DiagnosticsDialog
import com.example.dram_app.ui.components.DrumStage
import com.example.dram_app.ui.components.StudioTopBar
import com.example.dram_app.ui.components.TrackTimelineStrip
import com.example.dram_app.ui.theme.Dram_appTheme
import com.example.dram_app.ui.theme.LeftStickCyan
import com.example.dram_app.ui.theme.StudioBg
import com.example.dram_app.ui.theme.StudioSurfaceElevated
import com.example.dram_app.ui.theme.TextPrimary
import com.example.dram_app.ui.theme.TextSecondary
import com.example.dram_app.viewmodel.AirDrumViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val viewModel: AirDrumViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Dram_appTheme {
                AirDrumStudioScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBleStatus()
    }
}

@Composable
fun AirDrumStudioScreen(viewModel: AirDrumViewModel) {
    val state by viewModel.uiState.collectAsState()
    var showBleDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshBleStatus()
        if (viewModel.uiState.value.hasBlePermissions) {
            viewModel.startBleScan()
        }
    }

    // Auto-dismiss transient studio status banner after 3.2s
    LaunchedEffect(state.bannerMessage) {
        if (state.bannerMessage != null) {
            delay(3200L)
            viewModel.dismissBanner()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudioTopBar(
                selectedKit = state.selectedKit,
                bpm = state.bpm,
                metronomeEnabled = state.metronomeEnabled,
                currentBeat = state.currentBeat,
                activeGroove = state.activeGroove,
                isRecording = state.isRecording,
                isPlayingLoop = state.isPlayingLoop,
                hasRecordedNotes = state.recordedNotes.isNotEmpty(),
                leftStick = state.leftStick,
                rightStick = state.rightStick,
                onSelectKit = viewModel::selectKit,
                onBpmChange = viewModel::setBpm,
                onToggleMetronome = viewModel::toggleMetronome,
                onSelectGroove = viewModel::toggleGroove,
                onToggleRecord = viewModel::toggleRecording,
                onTogglePlayLoop = viewModel::toggleLoopPlayback,
                onClearRecording = viewModel::clearRecording,
                onOpenBleManager = {
                    viewModel.refreshBleStatus()
                    showBleDialog = true
                },
                onOpenDiagnostics = { showDiagnosticsDialog = true }
            )

            TrackTimelineStrip(
                selectedKit = state.selectedKit,
                leftStick = state.leftStick,
                rightStick = state.rightStick,
                assigningHand = state.assigningStickHand,
                recordedNotes = state.recordedNotes,
                loopDurationMs = state.loopDurationMs,
                playheadProgress = state.playheadProgress,
                isRecording = state.isRecording,
                isPlayingLoop = state.isPlayingLoop,
                outputVuPeak = state.outputVuPeak,
                onToggleAssignHand = viewModel::setAssigningStickHand
            )

            DrumStage(
                selectedKit = state.selectedKit,
                leftAssignedPad = state.leftStick.assignedPadId,
                rightAssignedPad = state.rightStick.assignedPadId,
                assigningHand = state.assigningStickHand,
                padFlashes = state.padFlashes,
                onPadHit = viewModel::onTouchPadHit,
                modifier = Modifier.weight(1f)
            )
        }

        // Transient notification pill (Low battery / BLE state / Binding feedback)
        AnimatedVisibility(
            visible = state.bannerMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            state.bannerMessage?.let { msg ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(StudioSurfaceElevated.copy(alpha = 0.95f))
                        .border(1.dp, LeftStickCyan.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                        .clickable { viewModel.dismissBanner() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.width(8.dp))
                    Text("×", color = TextSecondary, fontSize = 14.sp)
                }
            }
        }
    }

    if (showBleDialog) {
        BleManagerDialog(
            selectedKit = state.selectedKit,
            leftStick = state.leftStick,
            rightStick = state.rightStick,
            velocityGains = state.velocityGains,
            discoveredDevices = state.discoveredDevices,
            isScanning = state.isScanning,
            hasBlePermissions = state.hasBlePermissions,
            isBluetoothEnabled = state.isBluetoothEnabled,
            onRequestPermissions = {
                permissionLauncher.launch(viewModel.requiredBlePermissions())
            },
            onStartScan = {
                if (state.hasBlePermissions) {
                    viewModel.startBleScan()
                } else {
                    permissionLauncher.launch(viewModel.requiredBlePermissions())
                }
            },
            onStopScan = viewModel::stopBleScan,
            onBindAndConnect = viewModel::bindAndConnect,
            onReconnectStick = viewModel::reconnectStick,
            onDisconnectStick = viewModel::disconnectStick,
            onUnbindStick = viewModel::unbindStick,
            onAssignPad = viewModel::assignStickPad,
            onSetSensitivity = viewModel::setStickSensitivity,
            onRecenterGyro = viewModel::recenterStickGyro,
            onUpdateVelocityGains = viewModel::updateVelocityGains,
            onToggleVirtualSticks = viewModel::toggleVirtualSticks,
            onSimulateHit = viewModel::simulateGroup6StickHit,
            onSimulateDualHit = viewModel::simulateDualSimultaneousHit,
            onSimulateBleMidiHit = viewModel::simulateBleMidiHit,
            onSimulateLowBattery = viewModel::simulateLowBattery,
            onDismiss = {
                viewModel.stopBleScan()
                showBleDialog = false
            }
        )
    }

    if (showDiagnosticsDialog) {
        DiagnosticsDialog(
            diagnostics = state.diagnostics,
            leftStick = state.leftStick,
            rightStick = state.rightStick,
            onToggle50HitTest = viewModel::toggle50HitTest,
            onStartFalseTriggerTest = viewModel::startFalseTriggerTest,
            onStopFalseTriggerTest = viewModel::stopFalseTriggerTest,
            onResetDiagnostics = viewModel::resetDiagnostics,
            onDismiss = { showDiagnosticsDialog = false }
        )
    }
}
