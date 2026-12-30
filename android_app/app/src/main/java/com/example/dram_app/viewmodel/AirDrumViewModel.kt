package com.example.dram_app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.dram_app.audio.LowLatencyDrumEngine
import com.example.dram_app.ble.DrumProtocol
import com.example.dram_app.ble.DualStickBleManager
import com.example.dram_app.model.BackingGroove
import com.example.dram_app.model.BatteryTier
import com.example.dram_app.model.BleProtocolType
import com.example.dram_app.model.DiagnosticsState
import com.example.dram_app.model.DiscoveredBleDevice
import com.example.dram_app.model.DrumHitEvent
import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.HitSource
import com.example.dram_app.model.RecordedNote
import com.example.dram_app.model.StickConnectionState
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickSensitivity
import com.example.dram_app.model.StickState
import com.example.dram_app.model.VelocityGainConfig
import com.example.dram_app.model.VelocityLevel
import com.example.dram_app.sequencer.GrooveSequencer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PadFlashInfo(
    val counter: Long = 0L,
    val velocityLevel: VelocityLevel = VelocityLevel.MEDIUM,
    val source: HitSource = HitSource.TOUCH,
    val timestampMs: Long = 0L
)

data class AirDrumUiState(
    val selectedKit: DrumKitType = DrumKitType.ACOUSTIC_ROCK,
    val masterVolume: Float = 0.92f,
    val outputVuPeak: Float = 0f,
    val leftStick: StickState = StickState(StickHand.LEFT),
    val rightStick: StickState = StickState(StickHand.RIGHT),
    val velocityGains: VelocityGainConfig = VelocityGainConfig(),
    val discoveredDevices: List<DiscoveredBleDevice> = emptyList(),
    val isScanning: Boolean = false,
    val bpm: Int = 112,
    val metronomeEnabled: Boolean = false,
    val currentBeat: Int = -1,
    val activeGroove: BackingGroove? = null,
    val isRecording: Boolean = false,
    val isPlayingLoop: Boolean = false,
    val recordedNotes: List<RecordedNote> = emptyList(),
    val loopDurationMs: Long = 0L,
    val playheadProgress: Float = 0f,
    val assigningStickHand: StickHand? = null, // When non-null, tapping any drum pad assigns it to this stick!
    val padFlashes: Map<DrumPadId, PadFlashInfo> = emptyMap(),
    val diagnostics: DiagnosticsState = DiagnosticsState(),
    val bannerMessage: String? = null,
    val hasBlePermissions: Boolean = false,
    val isBluetoothEnabled: Boolean = false
)

class AirDrumViewModel(application: Application) : AndroidViewModel(application) {

    private val drumEngine = LowLatencyDrumEngine()
    private val bleManager: DualStickBleManager
    private val sequencer: GrooveSequencer

    private val _uiState = MutableStateFlow(AirDrumUiState())
    val uiState: StateFlow<AirDrumUiState> = _uiState.asStateFlow()

    private var falseTriggerTimerJob: Job? = null
    private var simSeqLeft = 0
    private var simSeqRight = 0

    init {
        drumEngine.start()

        bleManager = DualStickBleManager(
            context = application.applicationContext,
            onGroup6Packet = { hand, bytes, receiveNs, isMilliG -> handleGroup6Packet(hand, bytes, receiveNs, isMilliG) },
            onBleMidiPacket = { hand, bytes, receiveNs -> handleBleMidiPacket(hand, bytes, receiveNs) },
            onBatteryUpdated = { hand, percent, tier -> handleBatteryUpdate(hand, percent, tier) },
            onStickStateChanged = { hand, transform -> updateStick(hand, transform) },
            onScanListChanged = { list -> _uiState.update { it.copy(discoveredDevices = list) } },
            onScanningChanged = { scanning -> _uiState.update { it.copy(isScanning = scanning) } },
            onStatusToast = { msg -> showBanner(msg) }
        )

        sequencer = GrooveSequencer(
            scope = viewModelScope,
            onMetronomeTick = { beatIndex, accent ->
                drumEngine.triggerMetronome(accent = accent)
                _uiState.update { it.copy(currentBeat = beatIndex) }
            },
            onSequencedHit = { padId, velocity, source ->
                val gain = _uiState.value.velocityGains.gainFor(velocity) *
                    (if (source == HitSource.GROOVE) 0.72f else 0.92f)
                drumEngine.triggerPad(padId, velocity, gain)
                flashPad(padId, velocity, source)
            },
            onPlayheadUpdate = { progress, beat ->
                _uiState.update {
                    it.copy(
                        playheadProgress = progress,
                        currentBeat = if (beat >= 0) beat else it.currentBeat
                    )
                }
            },
            onRecordingFinished = { duration ->
                _uiState.update { it.copy(isRecording = false, loopDurationMs = duration) }
            }
        )

        val leftSaved = bleManager.loadPersistedStick(StickHand.LEFT)
        val rightSaved = bleManager.loadPersistedStick(StickHand.RIGHT)
        val savedGains = bleManager.loadVelocityGainConfig()

        _uiState.update {
            it.copy(
                leftStick = leftSaved,
                rightStick = rightSaved,
                velocityGains = savedGains,
                hasBlePermissions = bleManager.hasBlePermissions(),
                isBluetoothEnabled = bleManager.isBluetoothEnabled()
            )
        }

        // Lightweight VU meter refresh loop (~25 fps)
        viewModelScope.launch {
            while (isActive) {
                val peak = drumEngine.currentOutputPeak
                if (peak > 0.005f || _uiState.value.outputVuPeak > 0.005f) {
                    _uiState.update { it.copy(outputVuPeak = peak) }
                }
                delay(40L)
            }
        }
    }

    fun refreshBleStatus() {
        _uiState.update {
            it.copy(
                hasBlePermissions = bleManager.hasBlePermissions(),
                isBluetoothEnabled = bleManager.isBluetoothEnabled()
            )
        }
    }

    fun requiredBlePermissions(): Array<String> = bleManager.requiredPermissions()

    fun selectKit(kit: DrumKitType) {
        drumEngine.setKit(kit)
        _uiState.update { it.copy(selectedKit = kit) }
    }

    fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        drumEngine.masterVolume = clamped
        _uiState.update { it.copy(masterVolume = clamped) }
    }

    fun updateVelocityGains(config: VelocityGainConfig) {
        bleManager.saveVelocityGainConfig(config)
        _uiState.update { it.copy(velocityGains = config) }
    }

    fun setAssigningStickHand(hand: StickHand?) {
        _uiState.update {
            it.copy(
                assigningStickHand = if (it.assigningStickHand == hand) null else hand
            )
        }
    }

    fun assignStickPad(hand: StickHand, padId: DrumPadId) {
        if (!hand.ownsPad(padId)) {
            showBanner("${hand.label} 仅控制${if (hand == StickHand.LEFT) "左侧" else "右侧"} 4 个鼓面")
            return
        }
        bleManager.saveAssignedPad(hand, padId)
        updateStick(hand) { it.copy(assignedPadId = padId) }
        _uiState.update { it.copy(assigningStickHand = null) }
        // Preview the newly assigned sound immediately
        drumEngine.triggerPad(padId, VelocityLevel.MEDIUM, _uiState.value.velocityGains.mediumGain)
        flashPad(padId, VelocityLevel.MEDIUM, if (hand == StickHand.LEFT) HitSource.LEFT_STICK else HitSource.RIGHT_STICK)
    }

    fun setStickSensitivity(hand: StickHand, sensitivity: StickSensitivity) {
        bleManager.writeSensitivityConfig(hand, sensitivity)
        updateStick(hand) { it.copy(sensitivity = sensitivity) }
    }

    fun recenterStickGyro(hand: StickHand) {
        bleManager.writeRecenterGyro(hand)
        showBanner("已向 ${hand.label} 发送陀螺仪零点校准指令，请保持鼓槌正前方水平！")
    }

    // --- Touch Stage Trigger ---
    fun onTouchPadHit(padId: DrumPadId, velocityLevel: VelocityLevel) {
        val assigning = _uiState.value.assigningStickHand
        if (assigning != null) {
            assignStickPad(assigning, padId)
            return
        }

        val gain = _uiState.value.velocityGains.gainFor(velocityLevel)
        val dispatchMs = drumEngine.triggerPad(padId, velocityLevel, gain)
        flashPad(padId, velocityLevel, HitSource.TOUCH)

        val updatedRecording = sequencer.recordLiveHit(padId, velocityLevel, gain, HitSource.TOUCH)
        if (updatedRecording != null) {
            _uiState.update { it.copy(recordedNotes = updatedRecording) }
        }

        recordDiagnosticEvent(
            DrumHitEvent(
                timestampMs = System.currentTimeMillis(),
                source = HitSource.TOUCH,
                padId = padId,
                velocityLevel = velocityLevel,
                gain = gain,
                appLatencyMs = dispatchMs,
                protocolLabel = "触屏直击"
            ),
            isFromStick = false
        )
    }

    // --- BLE Packet Processing ---
    private fun handleGroup6Packet(hand: StickHand, data: ByteArray, receiveNs: Long, peakInMilliG: Boolean = true) {
        val packet = DrumProtocol.parseGroup6Event(data, peakInMilliG = peakInMilliG) ?: return
        val stickState = if (hand == StickHand.LEFT) _uiState.value.leftStick else _uiState.value.rightStick

        val seqAnalysis = DrumProtocol.analyzeSequence(stickState.lastSeq, packet.seqNumber)
        if (seqAnalysis.isDuplicate) {
            updateStick(hand) { it.copy(duplicatePackets = it.duplicatePackets + 1) }
            return
        }

        val rawTarget = packet.targetPad
        val padId = if (rawTarget != null && hand.ownsPad(rawTarget)) rawTarget else stickState.assignedPadId
        val hitSource = if (hand == StickHand.LEFT) HitSource.LEFT_STICK else HitSource.RIGHT_STICK

        if (packet.isSelectionOnly) {
            // Directional step gesture: switch stick's active drum & play soft preview tap
            bleManager.saveAssignedPad(hand, padId)
            updateStick(hand) {
                it.copy(
                    assignedPadId = padId,
                    lastSeq = packet.seqNumber
                )
            }
            drumEngine.triggerPad(padId, VelocityLevel.LIGHT, 0.14f)
            flashPad(padId, VelocityLevel.LIGHT, hitSource)
            return
        }

        val gain = _uiState.value.velocityGains.gainFor(packet.velocityLevel)
        drumEngine.triggerPad(padId, packet.velocityLevel, gain)
        val appLatencyMs = (System.nanoTime() - receiveNs) / 1_000_000f

        flashPad(padId, packet.velocityLevel, hitSource)

        val updatedRecording = sequencer.recordLiveHit(padId, packet.velocityLevel, gain, hitSource)

        updateStick(hand) {
            it.copy(
                assignedPadId = packet.targetPad ?: it.assignedPadId,
                lastPeakAccelG = packet.peakAccelG,
                lastSeq = packet.seqNumber,
                totalHits = it.totalHits + 1,
                droppedPackets = it.droppedPackets + seqAnalysis.droppedCount,
                lastHitTimestampMs = System.currentTimeMillis()
            )
        }
        if (updatedRecording != null) {
            _uiState.update { it.copy(recordedNotes = updatedRecording) }
        }

        val protoTag = if (packet.targetPad != null) "Gyro分区" else "G6-GATT"
        recordDiagnosticEvent(
            DrumHitEvent(
                timestampMs = System.currentTimeMillis(),
                source = hitSource,
                padId = padId,
                velocityLevel = packet.velocityLevel,
                gain = gain,
                peakAccelG = packet.peakAccelG,
                seqNumber = packet.seqNumber,
                appLatencyMs = appLatencyMs,
                protocolLabel = "$protoTag [${DrumProtocol.toHexString(data)}]"
            ),
            isFromStick = true
        )
    }

    private fun handleBleMidiPacket(hand: StickHand, data: ByteArray, receiveNs: Long) {
        val notes = DrumProtocol.parseBleMidiPacket(data)
        if (notes.isEmpty()) return
        val stickState = if (hand == StickHand.LEFT) _uiState.value.leftStick else _uiState.value.rightStick
        val hitSource = if (hand == StickHand.LEFT) HitSource.LEFT_STICK else HitSource.RIGHT_STICK

        for (noteOn in notes) {
            val padId = noteOn.mappedPad ?: stickState.assignedPadId
            // Blend continuous MIDI velocity (1..127) with 3-tier gain floor
            val continuousGain = (noteOn.velocity / 127f).coerceIn(0.25f, 1.0f)
            drumEngine.triggerPad(padId, noteOn.velocityLevel, continuousGain)
            val appLatencyMs = (System.nanoTime() - receiveNs) / 1_000_000f

            flashPad(padId, noteOn.velocityLevel, hitSource)
            val updatedRecording = sequencer.recordLiveHit(padId, noteOn.velocityLevel, continuousGain, hitSource)
            if (updatedRecording != null) {
                _uiState.update { it.copy(recordedNotes = updatedRecording) }
            }

            updateStick(hand) {
                it.copy(
                    totalHits = it.totalHits + 1,
                    lastHitTimestampMs = System.currentTimeMillis()
                )
            }

            recordDiagnosticEvent(
                DrumHitEvent(
                    timestampMs = System.currentTimeMillis(),
                    source = hitSource,
                    padId = padId,
                    velocityLevel = noteOn.velocityLevel,
                    gain = continuousGain,
                    appLatencyMs = appLatencyMs,
                    protocolLabel = "BLE-MIDI 0x%02X vel=%d".format(noteOn.note, noteOn.velocity)
                ),
                isFromStick = true
            )
        }
    }

    private fun handleBatteryUpdate(hand: StickHand, percent: Int, tier: BatteryTier) {
        updateStick(hand) {
            it.copy(batteryPercent = percent, batteryTier = tier)
        }
        if (tier == BatteryTier.LOW) {
            showBanner("⚠️ ${hand.label} 电量低 (${percent}%)，请及时通过 USB-C 充电")
        }
    }

    // --- BLE Scan & Connection Commands ---
    fun startBleScan() = bleManager.startScan()
    fun stopBleScan() = bleManager.stopScan()
    fun bindAndConnect(hand: StickHand, address: String, name: String) = bleManager.bindAndConnect(hand, address, name)
    fun reconnectStick(hand: StickHand) = bleManager.reconnectBoundStick(hand)
    fun disconnectStick(hand: StickHand) = bleManager.disconnectStick(hand)
    fun unbindStick(hand: StickHand) = bleManager.unbindStick(hand)

    // --- Virtual Drumstick Simulator (exercises real byte-level protocol parser!) ---
    fun toggleVirtualSticks(enabled: Boolean) {
        if (enabled) {
            updateStick(StickHand.LEFT) {
                it.copy(
                    deviceAddress = "SIM:06:00:00:00:01",
                    deviceName = "虚拟鼓槌-L (ESP32-C3)",
                    connectionState = StickConnectionState.CONNECTED,
                    protocolType = BleProtocolType.GROUP6_GATT,
                    batteryPercent = 86,
                    batteryTier = BatteryTier.HIGH,
                    rssi = -48,
                    isSimulated = true
                )
            }
            updateStick(StickHand.RIGHT) {
                it.copy(
                    deviceAddress = "SIM:06:00:00:00:02",
                    deviceName = "虚拟鼓槌-R (ESP32-C3)",
                    connectionState = StickConnectionState.CONNECTED,
                    protocolType = BleProtocolType.GROUP6_GATT,
                    batteryPercent = 72,
                    batteryTier = BatteryTier.HIGH,
                    rssi = -51,
                    isSimulated = true
                )
            }
            showBanner("已启用虚拟双鼓槌联调模式（实时模拟 6 字节 GATT 封包）")
        } else {
            if (_uiState.value.leftStick.isSimulated) unbindStick(StickHand.LEFT)
            if (_uiState.value.rightStick.isSimulated) unbindStick(StickHand.RIGHT)
        }
    }

    fun simulateGroup6StickHit(hand: StickHand, velocity: VelocityLevel, targetPad: DrumPadId? = null) {
        val peakG = when (velocity) {
            VelocityLevel.LIGHT -> 1.85f
            VelocityLevel.MEDIUM -> 4.60f
            VelocityLevel.HEAVY -> 9.80f
        }
        val seq = if (hand == StickHand.LEFT) (++simSeqLeft and 0xFF) else (++simSeqRight and 0xFF)
        val rawPacket = DrumProtocol.buildGroup6EventPacket(velocity, peakG, seq, peakInMilliG = true, targetPad = targetPad)
        handleGroup6Packet(hand, rawPacket, System.nanoTime(), peakInMilliG = true)
    }

    fun simulateDualSimultaneousHit(velocity: VelocityLevel) {
        simulateGroup6StickHit(StickHand.LEFT, velocity)
        simulateGroup6StickHit(StickHand.RIGHT, velocity)
    }

    fun simulateBleMidiHit(hand: StickHand, midiNote: Int, midiVelocity: Int) {
        val rawMidi = DrumProtocol.buildBleMidiNoteOnPacket(midiNote, midiVelocity)
        handleBleMidiPacket(hand, rawMidi, System.nanoTime())
    }

    fun simulateLowBattery(hand: StickHand) {
        val payload = byteArrayOf(15.toByte())
        DrumProtocol.parseBatteryPayload(payload)?.let {
            handleBatteryUpdate(hand, it.percent, it.tier)
        }
    }

    // --- Transport / Sequencer Controls ---
    fun setBpm(bpm: Int) {
        val clamped = bpm.coerceIn(40, 220)
        sequencer.bpm = clamped
        _uiState.update { it.copy(bpm = clamped) }
    }

    fun toggleMetronome() {
        val next = !_uiState.value.metronomeEnabled
        sequencer.setMetronome(next)
        _uiState.update { it.copy(metronomeEnabled = next) }
    }

    fun toggleGroove(groove: BackingGroove?) {
        val current = _uiState.value.activeGroove
        val target = if (current?.id == groove?.id) null else groove
        sequencer.selectGroove(target)
        _uiState.update {
            it.copy(
                activeGroove = target,
                bpm = target?.defaultBpm ?: it.bpm
            )
        }
    }

    fun toggleRecording() {
        if (_uiState.value.isRecording) {
            val notes = sequencer.stopRecording()
            _uiState.update {
                it.copy(
                    isRecording = false,
                    recordedNotes = notes,
                    loopDurationMs = sequencer.getLoopDurationMs()
                )
            }
        } else {
            sequencer.startRecording(clearExisting = _uiState.value.recordedNotes.isEmpty())
            _uiState.update {
                it.copy(
                    isRecording = true,
                    isPlayingLoop = false
                )
            }
        }
    }

    fun toggleLoopPlayback() {
        if (_uiState.value.isPlayingLoop) {
            sequencer.stopLoopPlayback()
            _uiState.update { it.copy(isPlayingLoop = false) }
        } else {
            if (_uiState.value.recordedNotes.isEmpty()) {
                showBanner("请先点击红色录音键录制一段鼓点")
                return
            }
            sequencer.startLoopPlayback()
            _uiState.update { it.copy(isPlayingLoop = true, isRecording = false) }
        }
    }

    fun clearRecording() {
        sequencer.clearRecording()
        _uiState.update {
            it.copy(
                isRecording = false,
                isPlayingLoop = false,
                recordedNotes = emptyList(),
                loopDurationMs = 0L,
                playheadProgress = 0f
            )
        }
    }

    // --- Course Diagnostics (Section 7 Test Verification) ---
    fun toggle50HitTest() {
        _uiState.update { state ->
            val next = !state.diagnostics.hitTestActive
            state.copy(
                diagnostics = state.diagnostics.copy(
                    hitTestActive = next,
                    hitTestCount = if (next) 0 else state.diagnostics.hitTestCount
                )
            )
        }
    }

    fun startFalseTriggerTest() {
        falseTriggerTimerJob?.cancel()
        _uiState.update {
            it.copy(
                diagnostics = it.diagnostics.copy(
                    falseTriggerActive = true,
                    falseTriggerSecondsLeft = 60,
                    falseTriggerCount = 0
                )
            )
        }
        falseTriggerTimerJob = viewModelScope.launch {
            var remaining = 60
            while (isActive && remaining > 0) {
                delay(1000L)
                remaining--
                _uiState.update {
                    it.copy(diagnostics = it.diagnostics.copy(falseTriggerSecondsLeft = remaining))
                }
            }
            _uiState.update {
                it.copy(diagnostics = it.diagnostics.copy(falseTriggerActive = false))
            }
        }
    }

    fun stopFalseTriggerTest() {
        falseTriggerTimerJob?.cancel()
        _uiState.update {
            it.copy(diagnostics = it.diagnostics.copy(falseTriggerActive = false))
        }
    }

    fun resetDiagnostics() {
        falseTriggerTimerJob?.cancel()
        _uiState.update { it.copy(diagnostics = DiagnosticsState()) }
        updateStick(StickHand.LEFT) { it.copy(totalHits = 0, droppedPackets = 0, duplicatePackets = 0) }
        updateStick(StickHand.RIGHT) { it.copy(totalHits = 0, droppedPackets = 0, duplicatePackets = 0) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun showBanner(message: String) {
        _uiState.update { it.copy(bannerMessage = message) }
    }

    private fun updateStick(hand: StickHand, transform: (StickState) -> StickState) {
        _uiState.update { state ->
            if (hand == StickHand.LEFT) {
                state.copy(leftStick = transform(state.leftStick))
            } else {
                state.copy(rightStick = transform(state.rightStick))
            }
        }
    }

    private fun flashPad(padId: DrumPadId, velocity: VelocityLevel, source: HitSource) {
        _uiState.update { state ->
            val current = state.padFlashes[padId]
            val next = PadFlashInfo(
                counter = (current?.counter ?: 0L) + 1L,
                velocityLevel = velocity,
                source = source,
                timestampMs = System.currentTimeMillis()
            )
            state.copy(padFlashes = state.padFlashes + (padId to next))
        }
    }

    private fun recordDiagnosticEvent(event: DrumHitEvent, isFromStick: Boolean) {
        _uiState.update { state ->
            val d = state.diagnostics
            val nextLatencies = (d.recentAppLatenciesMs + event.appLatencyMs).takeLast(60)
            val nextEvents = (listOf(event) + d.recentEvents).take(40)
            state.copy(
                diagnostics = d.copy(
                    hitTestCount = if (d.hitTestActive) d.hitTestCount + 1 else d.hitTestCount,
                    falseTriggerCount = if (d.falseTriggerActive && isFromStick) d.falseTriggerCount + 1 else d.falseTriggerCount,
                    lightHitCount = d.lightHitCount + if (event.velocityLevel == VelocityLevel.LIGHT) 1 else 0,
                    mediumHitCount = d.mediumHitCount + if (event.velocityLevel == VelocityLevel.MEDIUM) 1 else 0,
                    heavyHitCount = d.heavyHitCount + if (event.velocityLevel == VelocityLevel.HEAVY) 1 else 0,
                    recentAppLatenciesMs = nextLatencies,
                    recentEvents = nextEvents
                )
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        falseTriggerTimerJob?.cancel()
        sequencer.stopAll()
        bleManager.release()
        drumEngine.stop()
    }
}
