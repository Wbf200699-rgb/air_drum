package com.example.dram_app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.dram_app.model.BleProtocolType
import com.example.dram_app.model.DiscoveredBleDevice
import com.example.dram_app.model.DrumKitCatalog
import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.StickConnectionState
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickSensitivity
import com.example.dram_app.model.StickState
import com.example.dram_app.model.VelocityGainConfig
import com.example.dram_app.model.VelocityLevel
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

@Composable
fun BleManagerDialog(
    selectedKit: DrumKitType,
    leftStick: StickState,
    rightStick: StickState,
    velocityGains: VelocityGainConfig,
    discoveredDevices: List<DiscoveredBleDevice>,
    isScanning: Boolean,
    hasBlePermissions: Boolean,
    isBluetoothEnabled: Boolean,
    onRequestPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onBindAndConnect: (StickHand, String, String) -> Unit,
    onReconnectStick: (StickHand) -> Unit,
    onDisconnectStick: (StickHand) -> Unit,
    onUnbindStick: (StickHand) -> Unit,
    onAssignPad: (StickHand, DrumPadId) -> Unit,
    onSetSensitivity: (StickHand, StickSensitivity) -> Unit,
    onRecenterGyro: (StickHand) -> Unit,
    onUpdateVelocityGains: (VelocityGainConfig) -> Unit,
    onToggleVirtualSticks: (Boolean) -> Unit,
    onSimulateHit: (StickHand, VelocityLevel) -> Unit,
    onSimulateDualHit: (VelocityLevel) -> Unit,
    onSimulateBleMidiHit: (StickHand, Int, Int) -> Unit,
    onSimulateLowBattery: (StickHand) -> Unit,
    onDismiss: () -> Unit
) {
    var rightTab by remember { mutableIntStateOf(0) } // 0 = BLE Scan, 1 = Velocity, 2 = Simulator

    // Auto-start scanning as soon as the Bluetooth dialog opens
    LaunchedEffect(hasBlePermissions, isBluetoothEnabled) {
        if (hasBlePermissions && isBluetoothEnabled && !isScanning) {
            onStartScan()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f)
                .clip(RoundedCornerShape(16.dp))
                .background(StudioBg)
                .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "双无线鼓槌 BLE 连接与配置中心",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "同时兼容 第六组自定义 6字节 GATT 协议 & 课程标准 BLE-MIDI 协议",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(StudioSurfaceElevated)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = "关闭", tint = TextPrimary, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            // Two-column landscape body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left Column: Left & Right Stick Status + Config Cards
                Column(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StickDetailCard(
                        stick = leftStick,
                        selectedKit = selectedKit,
                        accent = LeftStickCyan,
                        onReconnect = { onReconnectStick(StickHand.LEFT) },
                        onDisconnect = { onDisconnectStick(StickHand.LEFT) },
                        onUnbind = { onUnbindStick(StickHand.LEFT) },
                        onAssignPad = { onAssignPad(StickHand.LEFT, it) },
                        onSetSensitivity = { onSetSensitivity(StickHand.LEFT, it) },
                        onRecenterGyro = { onRecenterGyro(StickHand.LEFT) }
                    )
                    StickDetailCard(
                        stick = rightStick,
                        selectedKit = selectedKit,
                        accent = RightStickAmber,
                        onReconnect = { onReconnectStick(StickHand.RIGHT) },
                        onDisconnect = { onDisconnectStick(StickHand.RIGHT) },
                        onUnbind = { onUnbindStick(StickHand.RIGHT) },
                        onAssignPad = { onAssignPad(StickHand.RIGHT, it) },
                        onSetSensitivity = { onSetSensitivity(StickHand.RIGHT, it) },
                        onRecenterGyro = { onRecenterGyro(StickHand.RIGHT) }
                    )
                }

                // Right Column: Tabbed Scan / Velocity / Simulator
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    // Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val tabs = listOf("蓝牙扫描", "三级力度增益", "虚拟鼓槌联调")
                        tabs.forEachIndexed { idx, title ->
                            val selected = rightTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) LeftStickCyan.copy(alpha = 0.2f) else StudioSurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) LeftStickCyan else StudioBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { rightTab = idx }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    color = if (selected) LeftStickCyan else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    when (rightTab) {
                        0 -> BleScanPanel(
                            discoveredDevices = discoveredDevices,
                            isScanning = isScanning,
                            hasBlePermissions = hasBlePermissions,
                            isBluetoothEnabled = isBluetoothEnabled,
                            onRequestPermissions = onRequestPermissions,
                            onStartScan = onStartScan,
                            onStopScan = onStopScan,
                            onBindAndConnect = onBindAndConnect
                        )

                        1 -> VelocityGainPanel(
                            config = velocityGains,
                            onUpdate = onUpdateVelocityGains,
                            onPreview = { level -> onSimulateHit(StickHand.LEFT, level) }
                        )

                        2 -> VirtualStickSimulatorPanel(
                            isVirtualEnabled = leftStick.isSimulated || rightStick.isSimulated,
                            onToggleVirtual = onToggleVirtualSticks,
                            onSimulateHit = onSimulateHit,
                            onSimulateDualHit = onSimulateDualHit,
                            onSimulateBleMidiHit = onSimulateBleMidiHit,
                            onSimulateLowBattery = onSimulateLowBattery
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickDetailCard(
    stick: StickState,
    selectedKit: DrumKitType,
    accent: Color,
    onReconnect: () -> Unit,
    onDisconnect: () -> Unit,
    onUnbind: () -> Unit,
    onAssignPad: (DrumPadId) -> Unit,
    onSetSensitivity: (StickSensitivity) -> Unit,
    onRecenterGyro: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioSurface)
            .border(
                1.dp,
                if (stick.isLowBattery) RecordRed else accent.copy(alpha = 0.45f),
                RoundedCornerShape(12.dp)
            )
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.2f))
                        .border(1.2.dp, accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stick.hand.shortCode, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "${stick.hand.label} · ${stick.deviceName ?: "未绑定设备"}",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = buildString {
                            append(stick.connectionState.label)
                            if (stick.protocolType != BleProtocolType.UNKNOWN) append(" · ${stick.protocolType.label}")
                            if (stick.rssi != null) append(" · ${stick.rssi} dBm")
                            if (stick.lastPeakAccelG > 0f) append(" · 峰值 %.2fg".format(stick.lastPeakAccelG))
                        },
                        color = if (stick.connectionState == StickConnectionState.CONNECTED) ConnectedGreen else TextSecondary,
                        fontSize = 10.sp
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ThreeBarBatteryIcon(tier = stick.batteryTier, modifier = Modifier.size(22.dp, 12.dp))
                Text(
                    text = stick.batteryPercent?.let { "$it% (${stick.batteryTier.label})" } ?: "--",
                    color = if (stick.isLowBattery) RecordRed else TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (stick.isLowBattery) FontWeight.Bold else FontWeight.Normal
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Assigned Drum Pad Chips (filtered to this hand's 4 drums)
        Text(
            text = if (stick.hand == StickHand.LEFT) "左手控制区 (4鼓)" else "右手控制区 (4鼓)",
            color = TextSecondary,
            fontSize = 10.sp
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            DrumKitCatalog.padsFor(selectedKit)
                .filter { stick.hand.ownsPad(it.id) }
                .forEach { pad ->
                val selected = stick.assignedPadId == pad.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) accent.copy(alpha = 0.25f) else StudioSurfaceElevated)
                        .border(1.dp, if (selected) accent else StudioBorder, RoundedCornerShape(6.dp))
                        .clickable { onAssignPad(pad.id) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = pad.shortName,
                        color = if (selected) accent else TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Sensitivity (writes to Group 6 GATT Config characteristic) + Connection actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("灵敏度:", color = TextSecondary, fontSize = 10.sp)
                StickSensitivity.entries.forEach { sens ->
                    val active = stick.sensitivity == sens
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (active) accent.copy(alpha = 0.2f) else StudioSurfaceElevated)
                            .border(1.dp, if (active) accent else StudioBorder, RoundedCornerShape(6.dp))
                            .clickable { onSetSensitivity(sens) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(sens.label, color = if (active) accent else TextSecondary, fontSize = 10.sp)
                    }
                }
            }

            if (stick.deviceAddress != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (stick.connectionState == StickConnectionState.CONNECTED) {
                        Text(
                            text = "方向回正",
                            color = LeftStickCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onRecenterGyro() }.padding(4.dp)
                        )
                        Text(
                            text = "断开",
                            color = WarningYellow,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { onDisconnect() }.padding(4.dp)
                        )
                    } else {
                        Text(
                            text = "重连",
                            color = ConnectedGreen,
                            fontSize = 11.sp,
                            modifier = Modifier.clickable { onReconnect() }.padding(4.dp)
                        )
                    }
                    Text(
                        text = "解绑",
                        color = RecordRed,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable { onUnbind() }.padding(4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BleScanPanel(
    discoveredDevices: List<DiscoveredBleDevice>,
    isScanning: Boolean,
    hasBlePermissions: Boolean,
    isBluetoothEnabled: Boolean,
    onRequestPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onBindAndConnect: (StickHand, String, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (!hasBlePermissions) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(WarningYellow.copy(alpha = 0.14f))
                    .border(1.dp, WarningYellow, RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("需要蓝牙扫描与连接权限才能发现 ESP32 鼓槌", color = WarningYellow, fontSize = 11.sp)
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = WarningYellow, contentColor = StudioBg)
                ) {
                    Text("立即授权", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (!isBluetoothEnabled) "请先在系统设置中开启蓝牙"
                else if (isScanning) "正在扫描 BLE 鼓槌 (${discoveredDevices.size})..."
                else "发现的 BLE 设备 (${discoveredDevices.size})",
                color = TextSecondary,
                fontSize = 11.sp
            )
            Button(
                onClick = { if (isScanning) onStopScan() else onStartScan() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isScanning) RecordRed else LeftStickCyan,
                    contentColor = StudioBg
                )
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isScanning) "停止扫描" else "扫描鼓槌", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(8.dp))

        if (discoveredDevices.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "请打开鼓槌电源开关（如 Mark-L / AirDrum-L）\nApp 正在自动搜索附近蓝牙鼓槌...\n若暂无实物，可切换至「虚拟鼓槌联调」标签测试",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(discoveredDevices, key = { it.address }) { dev ->
                    val isRecommendedStick = dev.protocolHint != BleProtocolType.UNKNOWN
                    val looksLeft = dev.name.endsWith("-L", ignoreCase = true)
                    val looksRight = dev.name.endsWith("-R", ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isRecommendedStick) LeftStickCyan.copy(alpha = 0.08f)
                                else StudioSurfaceElevated
                            )
                            .border(
                                1.dp,
                                if (isRecommendedStick) LeftStickCyan.copy(alpha = 0.55f) else StudioBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isRecommendedStick) "★ ${dev.name}" else dev.name,
                                color = if (isRecommendedStick) LeftStickCyan else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${dev.address} · ${dev.rssi} dBm · ${dev.protocolHint.label}",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(LeftStickCyan.copy(alpha = if (looksLeft) 0.35f else 0.18f))
                                    .border(if (looksLeft) 1.5.dp else 1.dp, LeftStickCyan, RoundedCornerShape(6.dp))
                                    .clickable { onBindAndConnect(StickHand.LEFT, dev.address, dev.name) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (looksLeft) "连接左手" else "绑左手",
                                    color = LeftStickCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RightStickAmber.copy(alpha = if (looksRight) 0.35f else 0.18f))
                                    .border(if (looksRight) 1.5.dp else 1.dp, RightStickAmber, RoundedCornerShape(6.dp))
                                    .clickable { onBindAndConnect(StickHand.RIGHT, dev.address, dev.name) }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (looksRight) "连接右手" else "绑右手",
                                    color = RightStickAmber,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VelocityGainPanel(
    config: VelocityGainConfig,
    onUpdate: (VelocityGainConfig) -> Unit,
    onPreview: (VelocityLevel) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "对应设计方案 5.4 节：按动态加速度峰值划分为轻 / 中 / 重三级力度，切换多力度合成音色并映射数字增益。",
            color = TextSecondary,
            fontSize = 11.sp
        )

        VelocityGainSliderRow(
            label = "等级 1 · 轻敲音量",
            value = config.lightGain,
            accent = ConnectedGreen,
            onChange = { onUpdate(config.copy(lightGain = it)) },
            onTest = { onPreview(VelocityLevel.LIGHT) }
        )
        VelocityGainSliderRow(
            label = "等级 2 · 中敲音量",
            value = config.mediumGain,
            accent = WarningYellow,
            onChange = { onUpdate(config.copy(mediumGain = it)) },
            onTest = { onPreview(VelocityLevel.MEDIUM) }
        )
        VelocityGainSliderRow(
            label = "等级 3 · 重敲音量",
            value = config.heavyGain,
            accent = RecordRed,
            onChange = { onUpdate(config.copy(heavyGain = it)) },
            onTest = { onPreview(VelocityLevel.HEAVY) }
        )

        OutlinedButton(onClick = { onUpdate(VelocityGainConfig()) }) {
            Text("恢复默认强对比档位 (16% / 52% / 120%)", fontSize = 11.sp, color = TextPrimary)
        }
    }
}

@Composable
private fun VelocityGainSliderRow(
    label: String,
    value: Float,
    accent: Color,
    onChange: (Float) -> Unit,
    onTest: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioSurfaceElevated)
            .padding(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$label: ${(value * 100).toInt()}%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "试听",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .border(1.dp, accent, RoundedCornerShape(5.dp))
                    .clickable { onTest() }
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0.08f..1.30f,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}

@Composable
private fun VirtualStickSimulatorPanel(
    isVirtualEnabled: Boolean,
    onToggleVirtual: (Boolean) -> Unit,
    onSimulateHit: (StickHand, VelocityLevel) -> Unit,
    onSimulateDualHit: (VelocityLevel) -> Unit,
    onSimulateBleMidiHit: (StickHand, Int, Int) -> Unit,
    onSimulateLowBattery: (StickHand) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(StudioSurfaceElevated)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("虚拟双鼓槌联调模式", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("构造真实 6 字节 GATT & 5 字节 BLE-MIDI 封包走完整解析链路", color = TextSecondary, fontSize = 10.sp)
            }
            Switch(checked = isVirtualEnabled, onCheckedChange = onToggleVirtual)
        }

        Text("第六组 6 字节 GATT 封包模拟 (01 01 <等级> <峰值LE> <序号>)", color = TextSecondary, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VelocityLevel.entries.forEach { vel ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(LeftStickCyan.copy(alpha = 0.16f))
                        .border(1.dp, LeftStickCyan, RoundedCornerShape(7.dp))
                        .clickable { onSimulateHit(StickHand.LEFT, vel) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("左手·${vel.label}", color = LeftStickCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VelocityLevel.entries.forEach { vel ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(RightStickAmber.copy(alpha = 0.16f))
                        .border(1.dp, RightStickAmber, RoundedCornerShape(7.dp))
                        .clickable { onSimulateHit(StickHand.RIGHT, vel) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("右手·${vel.label}", color = RightStickAmber, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(ConnectedGreen.copy(alpha = 0.18f))
                    .border(1.dp, ConnectedGreen, RoundedCornerShape(7.dp))
                    .clickable { onSimulateDualHit(VelocityLevel.HEAVY) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("双手并发重击 (F8)", color = ConnectedGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(RecordRed.copy(alpha = 0.16f))
                    .border(1.dp, RecordRed, RoundedCornerShape(7.dp))
                    .clickable { onSimulateLowBattery(StickHand.LEFT) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("模拟低电量告警 (F7)", color = RecordRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text("老师 PPT 标准 5 字节 BLE-MIDI 封包模拟 (80 80 90 <音符> <力度>)", color = TextSecondary, fontSize = 10.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                Triple("MIDI 大鼓 0x24", 36, 118),
                Triple("MIDI 军鼓 0x26", 38, 99),
                Triple("MIDI 吊镲 0x31", 49, 110)
            ).forEach { (title, note, vel) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
                        .clickable { onSimulateBleMidiHit(StickHand.RIGHT, note, vel) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, color = TextPrimary, fontSize = 10.sp)
                }
            }
        }
    }
}
