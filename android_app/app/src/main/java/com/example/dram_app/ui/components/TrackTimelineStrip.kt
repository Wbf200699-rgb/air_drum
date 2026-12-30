package com.example.dram_app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dram_app.model.DrumKitCatalog
import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.HitSource
import com.example.dram_app.model.RecordedNote
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickState
import com.example.dram_app.ui.theme.ConnectedGreen
import com.example.dram_app.ui.theme.LeftStickCyan
import com.example.dram_app.ui.theme.RecordRed
import com.example.dram_app.ui.theme.RightStickAmber
import com.example.dram_app.ui.theme.StudioBg
import com.example.dram_app.ui.theme.StudioBorder
import com.example.dram_app.ui.theme.StudioSurface
import com.example.dram_app.ui.theme.StudioSurfaceElevated
import com.example.dram_app.ui.theme.TextMuted
import com.example.dram_app.ui.theme.TextPrimary
import com.example.dram_app.ui.theme.TextSecondary
import com.example.dram_app.ui.theme.WarningYellow

/**
 * GarageBand-inspired compact track strip right below the transport bar:
 * - Left: Quick L/R drumstick timbre assignment toggles
 * - Center: Live mini MIDI note timeline track with playhead cursor
 * - Right: Master Stereo Output VU Peak Meter
 */
@Composable
fun TrackTimelineStrip(
    selectedKit: DrumKitType,
    leftStick: StickState,
    rightStick: StickState,
    assigningHand: StickHand?,
    recordedNotes: List<RecordedNote>,
    loopDurationMs: Long,
    playheadProgress: Float,
    isRecording: Boolean,
    isPlayingLoop: Boolean,
    outputVuPeak: Float,
    onToggleAssignHand: (StickHand) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(StudioBg)
            .border(1.dp, StudioBorder.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick Left/Right stick timbre binding toggles
        StickQuickBindButton(
            hand = StickHand.LEFT,
            assignedName = DrumKitCatalog.padName(selectedKit, leftStick.assignedPadId).substringBefore(" "),
            isAssigning = assigningHand == StickHand.LEFT,
            accent = LeftStickCyan,
            onClick = { onToggleAssignHand(StickHand.LEFT) }
        )

        StickQuickBindButton(
            hand = StickHand.RIGHT,
            assignedName = DrumKitCatalog.padName(selectedKit, rightStick.assignedPadId).substringBefore(" "),
            isAssigning = assigningHand == StickHand.RIGHT,
            accent = RightStickAmber,
            onClick = { onToggleAssignHand(StickHand.RIGHT) }
        )

        // Center: Assignment guidance OR GarageBand mini MIDI track strip
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(7.dp))
                .background(
                    when {
                        assigningHand != null ->
                            (if (assigningHand == StickHand.LEFT) LeftStickCyan else RightStickAmber).copy(alpha = 0.16f)
                        isRecording -> RecordRed.copy(alpha = 0.12f)
                        else -> StudioSurface
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        assigningHand == StickHand.LEFT -> LeftStickCyan
                        assigningHand == StickHand.RIGHT -> RightStickAmber
                        isRecording -> RecordRed.copy(alpha = 0.7f)
                        else -> StudioBorder
                    },
                    shape = RoundedCornerShape(7.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (assigningHand != null) {
                Text(
                    text = "请直接点击下方舞台上任意鼓面，绑定为「${assigningHand.label}」音色（再点按钮取消）",
                    color = if (assigningHand == StickHand.LEFT) LeftStickCyan else RightStickAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    val w = size.width
                    val h = size.height

                    // 16-step beat grid lines
                    for (step in 1 until 16) {
                        val x = w * (step / 16f)
                        val isBarBeat = (step % 4 == 0)
                        drawLine(
                            color = StudioBorder.copy(alpha = if (isBarBeat) 0.85f else 0.35f),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = if (isBarBeat) 1.5f else 0.8f
                        )
                    }

                    // Recorded MIDI note bars (like GarageBand green region track)
                    if (recordedNotes.isNotEmpty()) {
                        val spanMs = maxOf(
                            loopDurationMs,
                            (recordedNotes.maxOfOrNull { it.timeOffsetMs } ?: 1000L) + 250L,
                            2000L
                        ).toFloat()
                        val padCount = DrumPadId.entries.size.toFloat()

                        for (note in recordedNotes) {
                            val x = ((note.timeOffsetMs / spanMs) * w).coerceIn(0f, w - 5f)
                            val row = note.padId.ordinal / padCount
                            val y = (1f - row) * (h - 4f)
                            val color = when (note.source) {
                                HitSource.LEFT_STICK -> LeftStickCyan
                                HitSource.RIGHT_STICK -> RightStickAmber
                                else -> ConnectedGreen
                            }
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(x, y),
                                size = Size(6f, 3.8f),
                                cornerRadius = CornerRadius(1.5f, 1.5f)
                            )
                        }
                    }

                    // Moving Playhead needle
                    if (isPlayingLoop || isRecording || playheadProgress > 0f) {
                        val px = (playheadProgress * w).coerceIn(0f, w)
                        drawLine(
                            color = if (isRecording) RecordRed else TextPrimary,
                            start = Offset(px, 0f),
                            end = Offset(px, h),
                            strokeWidth = 2.2f
                        )
                    }
                }

                if (recordedNotes.isEmpty() && !isRecording) {
                    Text(
                        text = "音轨就绪 · 点击「录音」或挥动蓝牙鼓槌即兴演奏",
                        color = TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // Right: Live Studio VU Peak Meter
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 4.dp)
        ) {
            Text(
                text = "OUT",
                color = TextSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(5.dp))
            Canvas(
                modifier = Modifier
                    .width(54.dp)
                    .height(10.dp)
            ) {
                drawRoundRect(
                    color = StudioBg,
                    cornerRadius = CornerRadius(3f, 3f)
                )
                val fillW = (size.width * outputVuPeak.coerceIn(0f, 1f))
                if (fillW > 1f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(ConnectedGreen, WarningYellow, RecordRed)
                        ),
                        size = Size(fillW, size.height),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StickQuickBindButton(
    hand: StickHand,
    assignedName: String,
    isAssigning: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(7.dp))
            .background(if (isAssigning) accent.copy(alpha = 0.25f) else StudioSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (isAssigning) accent else StudioBorder,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${hand.shortCode}:",
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = assignedName,
            color = TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
