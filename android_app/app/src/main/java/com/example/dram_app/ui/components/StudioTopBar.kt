package com.example.dram_app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dram_app.model.BackingGroove
import com.example.dram_app.model.BatteryTier
import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.PresetGrooves
import com.example.dram_app.model.StickConnectionState
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickState
import com.example.dram_app.ui.theme.BrassGold
import com.example.dram_app.ui.theme.ConnectedGreen
import com.example.dram_app.ui.theme.LeftStickCyan
import com.example.dram_app.ui.theme.RecordRed
import com.example.dram_app.ui.theme.RightStickAmber
import com.example.dram_app.ui.theme.StudioBorder
import com.example.dram_app.ui.theme.StudioSurface
import com.example.dram_app.ui.theme.StudioSurfaceElevated
import com.example.dram_app.ui.theme.TextMuted
import com.example.dram_app.ui.theme.TextPrimary
import com.example.dram_app.ui.theme.TextSecondary
import com.example.dram_app.ui.theme.WarningYellow

@Composable
fun StudioTopBar(
    selectedKit: DrumKitType,
    bpm: Int,
    metronomeEnabled: Boolean,
    currentBeat: Int,
    activeGroove: BackingGroove?,
    isRecording: Boolean,
    isPlayingLoop: Boolean,
    hasRecordedNotes: Boolean,
    leftStick: StickState,
    rightStick: StickState,
    onSelectKit: (DrumKitType) -> Unit,
    onBpmChange: (Int) -> Unit,
    onToggleMetronome: () -> Unit,
    onSelectGroove: (BackingGroove?) -> Unit,
    onToggleRecord: () -> Unit,
    onTogglePlayLoop: () -> Unit,
    onClearRecording: () -> Unit,
    onOpenBleManager: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    var kitMenuExpanded by remember { mutableStateOf(false) }
    var grooveMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioSurface)
            .border(width = 1.dp, color = StudioBorder)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Kit selector (GarageBand instrument picker)
        Box {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                    .clickable { kitMenuExpanded = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            when (selectedKit) {
                                DrumKitType.ACOUSTIC_ROCK -> BrassGold
                                DrumKitType.CHINESE_PERCUSSION -> RecordRed
                                DrumKitType.ELECTRONIC_808 -> LeftStickCyan
                            }
                        )
                )
                Spacer(Modifier.width(7.dp))
                Column {
                    Text(
                        text = selectedKit.displayName,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedKit.subtitle,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "切换鼓组",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            DropdownMenu(
                expanded = kitMenuExpanded,
                onDismissRequest = { kitMenuExpanded = false },
                containerColor = StudioSurfaceElevated
            ) {
                DrumKitType.entries.forEach { kit ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = kit.displayName,
                                    color = if (kit == selectedKit) LeftStickCyan else TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(text = kit.subtitle, color = TextSecondary, fontSize = 11.sp)
                            }
                        },
                        onClick = {
                            kitMenuExpanded = false
                            onSelectKit(kit)
                        }
                    )
                }
            }
        }

        // Center: GarageBand Transport + Groove + Metronome
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Play / Stop Loop
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isPlayingLoop) ConnectedGreen.copy(alpha = 0.22f) else StudioSurfaceElevated)
                    .border(
                        1.dp,
                        if (isPlayingLoop) ConnectedGreen else StudioBorder,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onTogglePlayLoop() }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPlayingLoop) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(ConnectedGreen, RoundedCornerShape(2.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "回放",
                            tint = if (hasRecordedNotes) TextPrimary else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (isPlayingLoop) "停止" else "回放",
                        color = if (isPlayingLoop) ConnectedGreen else if (hasRecordedNotes) TextPrimary else TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Record Toggle
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isRecording) RecordRed.copy(alpha = 0.25f) else StudioSurfaceElevated)
                    .border(1.dp, if (isRecording) RecordRed else StudioBorder, RoundedCornerShape(8.dp))
                    .clickable { onToggleRecord() }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(RecordRed)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isRecording) "录制中" else "录音",
                        color = if (isRecording) RecordRed else TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Clear Track
            if (hasRecordedNotes) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                        .clickable { onClearRecording() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "清空录音",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Backing Groove selector
            Box {
                Row(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (activeGroove != null) RightStickAmber.copy(alpha = 0.2f) else StudioSurfaceElevated
                        )
                        .border(
                            1.dp,
                            if (activeGroove != null) RightStickAmber else StudioBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { grooveMenuExpanded = true }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeGroove?.name?.substringBefore(" ") ?: "伴奏",
                        color = if (activeGroove != null) RightStickAmber else TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "选择伴奏",
                        tint = if (activeGroove != null) RightStickAmber else TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }

                DropdownMenu(
                    expanded = grooveMenuExpanded,
                    onDismissRequest = { grooveMenuExpanded = false },
                    containerColor = StudioSurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("关闭伴奏", color = TextSecondary, fontSize = 13.sp) },
                        onClick = {
                            grooveMenuExpanded = false
                            onSelectGroove(null)
                        }
                    )
                    PresetGrooves.all.forEach { groove ->
                        val active = activeGroove?.id == groove.id
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "${groove.name} (${groove.defaultBpm} BPM)",
                                    color = if (active) RightStickAmber else TextPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                            },
                            onClick = {
                                grooveMenuExpanded = false
                                onSelectGroove(groove)
                            }
                        )
                    }
                }
            }

            // Metronome + BPM
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (metronomeEnabled) LeftStickCyan.copy(alpha = 0.16f) else StudioSurfaceElevated)
                    .border(
                        1.dp,
                        if (metronomeEnabled) LeftStickCyan else StudioBorder,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "−",
                    color = TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onBpmChange(bpm - 4) }
                        .padding(horizontal = 4.dp)
                )
                Column(
                    modifier = Modifier.clickable { onToggleMetronome() },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "$bpm BPM",
                        color = if (metronomeEnabled) LeftStickCyan else TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (b in 0..3) {
                            val lit = (metronomeEnabled || activeGroove != null) && currentBeat == b
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            lit && b == 0 -> RightStickAmber
                                            lit -> LeftStickCyan
                                            else -> TextMuted.copy(alpha = 0.4f)
                                        }
                                    )
                            )
                        }
                    }
                }
                Text(
                    text = "+",
                    color = TextSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onBpmChange(bpm + 4) }
                        .padding(horizontal = 4.dp)
                )
            }
        }

        // Right: Dual Stick Status Pills (F7 Indicator) + Prominent Connect Button + Diagnostics
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StickStatusPill(stick = leftStick, onClick = onOpenBleManager)
            StickStatusPill(stick = rightStick, onClick = onOpenBleManager)

            val anyConnected = leftStick.connectionState == StickConnectionState.CONNECTED ||
                rightStick.connectionState == StickConnectionState.CONNECTED
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (anyConnected) ConnectedGreen.copy(alpha = 0.18f)
                        else LeftStickCyan.copy(alpha = 0.22f)
                    )
                    .border(
                        1.dp,
                        if (anyConnected) ConnectedGreen else LeftStickCyan,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { onOpenBleManager() }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (anyConnected) "蓝牙管理" else "连接蓝牙",
                    color = if (anyConnected) ConnectedGreen else LeftStickCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                    .clickable { onOpenDiagnostics() }
                    .padding(horizontal = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "验收与协议",
                        tint = TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "验收",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun StickStatusPill(
    stick: StickState,
    onClick: () -> Unit
) {
    val accent = if (stick.hand == StickHand.LEFT) LeftStickCyan else RightStickAmber
    val statusColor = when (stick.connectionState) {
        StickConnectionState.CONNECTED -> if (stick.isLowBattery) RecordRed else ConnectedGreen
        StickConnectionState.DISCOVERED, StickConnectionState.CONNECTING -> WarningYellow
        StickConnectionState.DISCONNECTED, StickConnectionState.UNBOUND -> TextMuted
    }

    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (stick.isLowBattery) RecordRed.copy(alpha = 0.2f)
                else StudioSurfaceElevated
            )
            .border(
                width = 1.dp,
                color = when {
                    stick.isLowBattery -> RecordRed
                    stick.connectionState == StickConnectionState.CONNECTED -> accent.copy(alpha = 0.7f)
                    else -> StudioBorder
                },
                shape = RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Hand badge
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f))
                .border(1.dp, accent, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stick.hand.shortCode,
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        // Connection status dot
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(statusColor)
        )

        // 3-tier battery gauge (Group 6 F7 requirement)
        ThreeBarBatteryIcon(
            tier = stick.batteryTier,
            modifier = Modifier.size(width = 20.dp, height = 11.dp)
        )

        Text(
            text = when {
                stick.isLowBattery -> "低电"
                stick.batteryPercent != null -> "${stick.batteryPercent}%"
                stick.connectionState == StickConnectionState.CONNECTED -> "在线"
                stick.connectionState == StickConnectionState.DISCOVERED -> "开机"
                else -> "蓝牙"
            },
            color = if (stick.isLowBattery) RecordRed else TextSecondary,
            fontSize = 10.sp,
            fontWeight = if (stick.isLowBattery) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
fun ThreeBarBatteryIcon(
    tier: BatteryTier,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val bodyW = size.width * 0.86f
        val bodyH = size.height
        val strokeColor = when (tier) {
            BatteryTier.LOW -> RecordRed
            BatteryTier.UNKNOWN -> TextMuted
            else -> TextSecondary
        }

        // Outer shell
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset.Zero,
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(2.5f, 2.5f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f)
        )
        // Positive cap
        drawRect(
            color = strokeColor,
            topLeft = Offset(bodyW + 1f, bodyH * 0.28f),
            size = Size(size.width - bodyW - 1f, bodyH * 0.44f)
        )

        val barsLit = tier.level // 0, 1, 2, or 3
        val fillColor = when (tier) {
            BatteryTier.HIGH -> ConnectedGreen
            BatteryTier.MEDIUM -> WarningYellow
            BatteryTier.LOW -> RecordRed
            BatteryTier.UNKNOWN -> Color.Transparent
        }
        val pad = 2.5f
        val gap = 1.6f
        val barW = (bodyW - pad * 2f - gap * 2f) / 3f
        val barH = bodyH - pad * 2f
        for (idx in 0 until 3) {
            if (idx < barsLit) {
                drawRect(
                    color = fillColor,
                    topLeft = Offset(pad + idx * (barW + gap), pad),
                    size = Size(barW, barH)
                )
            }
        }
    }
}
