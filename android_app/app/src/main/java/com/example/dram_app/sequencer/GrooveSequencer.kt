package com.example.dram_app.sequencer

import android.os.SystemClock
import com.example.dram_app.model.BackingGroove
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.HitSource
import com.example.dram_app.model.RecordedNote
import com.example.dram_app.model.VelocityLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * GarageBand-style Metronome, Backing Rhythm Groove Sequencer, and Performance Loop Recorder.
 */
class GrooveSequencer(
    private val scope: CoroutineScope,
    private val onMetronomeTick: (beatIndex: Int, accent: Boolean) -> Unit,
    private val onSequencedHit: (padId: DrumPadId, velocity: VelocityLevel, source: HitSource) -> Unit,
    private val onPlayheadUpdate: (progress01: Float, currentBeat: Int) -> Unit,
    private val onRecordingFinished: (durationMs: Long) -> Unit
) {
    @Volatile
    var bpm: Int = 112
        set(value) {
            field = value.coerceIn(40, 220)
        }

    @Volatile
    var metronomeEnabled: Boolean = false

    @Volatile
    var activeGroove: BackingGroove? = null

    @Volatile
    var isRecording: Boolean = false
        private set

    @Volatile
    var isPlayingLoop: Boolean = false
        private set

    private val recordedNotesLock = Any()
    private val recordedNotes = mutableListOf<RecordedNote>()
    private var recordStartMs: Long = 0L
    private var loopDurationMs: Long = 0L

    private var clockJob: Job? = null
    private var playbackJob: Job? = null

    fun setMetronome(enabled: Boolean) {
        metronomeEnabled = enabled
        ensureClockRunningIfNeeded()
    }

    fun selectGroove(groove: BackingGroove?) {
        activeGroove = groove
        if (groove != null) {
            bpm = groove.defaultBpm
        }
        ensureClockRunningIfNeeded()
    }

    fun startRecording(clearExisting: Boolean = false) {
        if (clearExisting) {
            synchronized(recordedNotesLock) { recordedNotes.clear() }
            loopDurationMs = 0L
        }
        stopLoopPlayback()
        recordStartMs = SystemClock.elapsedRealtime()
        isRecording = true
        ensureClockRunningIfNeeded()
    }

    fun stopRecording(): List<RecordedNote> {
        if (!isRecording) return snapshotNotes()
        isRecording = false
        val elapsed = (SystemClock.elapsedRealtime() - recordStartMs).coerceAtLeast(1000L)
        // Quantize loop length nicely to whole bars (4 beats) for smooth GarageBand-like looping
        val barMs = (60_000.0 / bpm * 4.0).toLong().coerceAtLeast(1000L)
        val bars = ((elapsed + barMs / 2) / barMs).coerceAtLeast(1L)
        loopDurationMs = bars * barMs
        onRecordingFinished(loopDurationMs)
        return snapshotNotes()
    }

    fun recordLiveHit(padId: DrumPadId, velocity: VelocityLevel, gain: Float, source: HitSource): List<RecordedNote>? {
        if (!isRecording) return null
        val offset = (SystemClock.elapsedRealtime() - recordStartMs).coerceAtLeast(0L)
        synchronized(recordedNotesLock) {
            recordedNotes.add(
                RecordedNote(
                    timeOffsetMs = offset,
                    padId = padId,
                    velocityLevel = velocity,
                    gain = gain,
                    source = source
                )
            )
            return recordedNotes.toList()
        }
    }

    fun startLoopPlayback() {
        val notes = snapshotNotes()
        if (notes.isEmpty()) return
        if (isRecording) stopRecording()
        stopLoopPlayback()

        val duration = loopDurationMs.coerceAtLeast(
            (notes.maxOfOrNull { it.timeOffsetMs } ?: 1000L) + 400L
        )
        isPlayingLoop = true
        playbackJob = scope.launch {
            while (isActive && isPlayingLoop) {
                val loopStart = SystemClock.elapsedRealtime()
                val sorted = snapshotNotes().sortedBy { it.timeOffsetMs }
                var nextIdx = 0
                while (isActive && isPlayingLoop) {
                    val elapsed = SystemClock.elapsedRealtime() - loopStart
                    if (elapsed >= duration) break

                    while (nextIdx < sorted.size && sorted[nextIdx].timeOffsetMs <= elapsed) {
                        val n = sorted[nextIdx++]
                        onSequencedHit(n.padId, n.velocityLevel, HitSource.LOOP_PLAYBACK)
                    }
                    onPlayheadUpdate((elapsed.toFloat() / duration).coerceIn(0f, 1f), -1)
                    delay(8L)
                }
            }
            onPlayheadUpdate(0f, -1)
        }
    }

    fun stopLoopPlayback() {
        isPlayingLoop = false
        playbackJob?.cancel()
        playbackJob = null
        onPlayheadUpdate(0f, -1)
    }

    fun clearRecording() {
        isRecording = false
        stopLoopPlayback()
        synchronized(recordedNotesLock) {
            recordedNotes.clear()
        }
        loopDurationMs = 0L
    }

    fun snapshotNotes(): List<RecordedNote> = synchronized(recordedNotesLock) { recordedNotes.toList() }

    fun getLoopDurationMs(): Long = loopDurationMs

    private fun ensureClockRunningIfNeeded() {
        val shouldRun = metronomeEnabled || activeGroove != null || isRecording
        if (!shouldRun) {
            clockJob?.cancel()
            clockJob = null
            onPlayheadUpdate(0f, -1)
            return
        }
        if (clockJob?.isActive == true) return

        clockJob = scope.launch {
            var step = 0 // 0..15 (16th notes per 4/4 bar)
            var nextStepTimeMs = SystemClock.elapsedRealtime()

            while (isActive && (metronomeEnabled || activeGroove != null || isRecording)) {
                val now = SystemClock.elapsedRealtime()
                if (now >= nextStepTimeMs) {
                    val stepDurationMs = (60_000.0 / bpm / 4.0).toLong().coerceAtLeast(45L)
                    val beatIndex = step / 4

                    // Quarter note metronome tick
                    if (step % 4 == 0) {
                        if (metronomeEnabled) {
                            onMetronomeTick(beatIndex, beatIndex == 0)
                        }
                        if (!isPlayingLoop) {
                            onPlayheadUpdate((step / 16f), beatIndex)
                        }
                    }

                    // Active backing groove hits on this 16th step
                    val groove = activeGroove
                    if (groove != null) {
                        for (hit in groove.hits) {
                            if (hit.stepIndex == step) {
                                onSequencedHit(hit.padId, hit.velocityLevel, HitSource.GROOVE)
                            }
                        }
                    }

                    step = (step + 1) % 16
                    nextStepTimeMs += stepDurationMs
                    // Prevent drift catch-up burst if paused/slept
                    if (now - nextStepTimeMs > 250L) {
                        nextStepTimeMs = now + stepDurationMs
                    }
                }
                delay(6L)
            }
            onPlayheadUpdate(0f, -1)
        }
    }

    fun stopAll() {
        metronomeEnabled = false
        activeGroove = null
        isRecording = false
        stopLoopPlayback()
        clockJob?.cancel()
        clockJob = null
    }
}
