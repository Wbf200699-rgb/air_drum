package com.example.dram_app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.dram_app.ble.DrumProtocol
import com.example.dram_app.model.DiagnosticsState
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
 * Course Section 7 Acceptance Test & Protocol Inspector Dialog:
 * - 50-Hit Recognition Rate test (target >= 45/50 = 90%)
 * - 1-Minute False Trigger test (target <= 2/min)
 * - 3-Tier Velocity histogram & App dispatch latency + packet loss telemetry
 * - Firmware BLE GATT & BLE-MIDI UUID/Frame cheat-sheet
 */
@Composable
fun DiagnosticsDialog(
    diagnostics: DiagnosticsState,
    leftStick: StickState,
    rightStick: StickState,
    onToggle50HitTest: () -> Unit,
    onStartFalseTriggerTest: () -> Unit,
    onStopFalseTriggerTest: () -> Unit,
    onResetDiagnostics: () -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = Acceptance & Packet Log, 1 = Protocol Cheat Sheet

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("课程测试验收与协议监控", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    listOf("验收指标与封包日志", "ESP32-C3 协议对接说明").forEachIndexed { idx, title ->
                        val active = tab == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) LeftStickCyan.copy(alpha = 0.2f) else StudioSurfaceElevated)
                                .border(1.dp, if (active) LeftStickCyan else StudioBorder, RoundedCornerShape(7.dp))
                                .clickable { tab = idx }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(title, color = if (active) LeftStickCyan else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onResetDiagnostics) {
                        Text("清零统计", color = TextSecondary, fontSize = 11.sp)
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
            }

            Spacer(Modifier.height(10.dp))

            if (tab == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Left: Structured Acceptance Test Cards
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1) 50-Hit Recognition Rate
                        val ratePct = (diagnostics.hitTestCount.coerceAtMost(50) / 50f * 100f).toInt()
                        val pass50 = diagnostics.hitTestCount >= 45
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurface)
                                .border(1.dp, if (pass50) ConnectedGreen else StudioBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("1. 敲击识别率测试 (目标 ≥90% 即 ≥45/50)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "当前已识别: ${diagnostics.hitTestCount} / 50 次 ($ratePct%) ${if (pass50) "✓ 达标" else ""}",
                                        color = if (pass50) ConnectedGreen else WarningYellow,
                                        fontSize = 11.sp
                                    )
                                }
                                Button(
                                    onClick = onToggle50HitTest,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (diagnostics.hitTestActive) RecordRed else LeftStickCyan,
                                        contentColor = StudioBg
                                    )
                                ) {
                                    Text(if (diagnostics.hitTestActive) "结束计数" else "开始50次测试", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 2) 1-Minute False Trigger Test
                        val passFalse = !diagnostics.falseTriggerActive &&
                            diagnostics.falseTriggerSecondsLeft == 0 &&
                            diagnostics.falseTriggerCount <= 2
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurface)
                                .border(
                                    1.dp,
                                    when {
                                        diagnostics.falseTriggerCount > 2 -> RecordRed
                                        passFalse -> ConnectedGreen
                                        else -> StudioBorder
                                    },
                                    RoundedCornerShape(10.dp)
                                )
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("2. 1 分钟静止/慢移误触发测试 (目标 ≤2 次/分)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "剩余 ${diagnostics.falseTriggerSecondsLeft}s · 鼓槌误触发: ${diagnostics.falseTriggerCount} 次",
                                        color = if (diagnostics.falseTriggerCount > 2) RecordRed else ConnectedGreen,
                                        fontSize = 11.sp
                                    )
                                }
                                Button(
                                    onClick = {
                                        if (diagnostics.falseTriggerActive) onStopFalseTriggerTest() else onStartFalseTriggerTest()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (diagnostics.falseTriggerActive) RecordRed else RightStickAmber,
                                        contentColor = StudioBg
                                    )
                                ) {
                                    Text(if (diagnostics.falseTriggerActive) "停止计时" else "开始60s测试", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // 3) Velocity Tier + Latency + Packet Integrity Telemetry
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurface)
                                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("3. 力度分级与链路遥测", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "力度分布: 轻敲 ${diagnostics.lightHitCount} | 中敲 ${diagnostics.mediumHitCount} | 重敲 ${diagnostics.heavyHitCount}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                "APP 侧音频调度延迟: 平均 %.2f ms / 峰值 %.2f ms (总端到端预算 ≤50ms)".format(
                                    diagnostics.avgAppLatencyMs,
                                    diagnostics.maxAppLatencyMs
                                ),
                                color = LeftStickCyan,
                                fontSize = 11.sp
                            )
                            Text(
                                "左手封包: 命中 ${leftStick.totalHits} / 丢包 ${leftStick.droppedPackets} / 去重 ${leftStick.duplicatePackets}   |   " +
                                    "右手封包: 命中 ${rightStick.totalHits} / 丢包 ${rightStick.droppedPackets} / 去重 ${rightStick.duplicatePackets}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Right: Live Event / Hex Packet Log
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioSurface)
                            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text("实时敲击与 BLE 封包日志 (最新 40 条)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        if (diagnostics.recentEvents.isEmpty()) {
                            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                                Text("暂无触发记录，挥动鼓槌或点击鼓面即可查看实时帧", color = TextMuted, fontSize = 11.sp)
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(diagnostics.recentEvents, key = { it.id }) { ev ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(StudioSurfaceElevated)
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "[${ev.source.label}] ${ev.padId.name} · ${ev.velocityLevel.label}" +
                                                (ev.peakAccelG?.let { " · %.2fg".format(it) } ?: "") +
                                                (ev.seqNumber?.let { " · #$it" } ?: ""),
                                            color = TextPrimary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = "%.2fms  ${ev.protocolLabel}".format(ev.appLatencyMs),
                                            color = LeftStickCyan,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Firmware Protocol Cheat Sheet
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurface)
                        .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("一、第六组自定义 BLE GATT 协议 (ESP32-C3 + LIS2DW12TR)", color = LeftStickCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    ProtocolCodeBlock(
                        """
                        Service UUID:        ${DrumProtocol.GROUP6_SERVICE_UUID}
                        Drum Event (Notify): ${DrumProtocol.GROUP6_DRUM_EVENT_UUID}
                        Battery (Read/Ntfy): ${DrumProtocol.GROUP6_BATTERY_UUID} (同时兼容标准 0x180F/0x2A19)
                        Config (Write):      ${DrumProtocol.GROUP6_CONFIG_UUID}

                        [Drum Event 6字节载荷 <BBBHB]
                        Byte 0: 协议版本 = 0x01
                        Byte 1: 事件类型 = 0x01 (敲击急停)
                        Byte 2: 力度等级 = 0x01(轻) / 0x02(中) / 0x03(重)
                        Byte 3..4: 峰值加速度 uint16 小端 (单位 mg，例如 1250 = 1.25g)
                        Byte 5: 事件序号 uint8 (0..255，用于 APP 检测丢包与去重)

                        [Config Write 载荷 (APP -> 鼓槌)]
                        Byte 0: 灵敏度(1低/2标准/3高) | Byte 1: 角色(1左/2右)
                        """.trimIndent()
                    )

                    Text("二、老师 PPT 标准 BLE-MIDI 协议 (ESP32 通用兼容)", color = RightStickAmber, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    ProtocolCodeBlock(
                        """
                        BLE-MIDI Service:        ${DrumProtocol.BLE_MIDI_SERVICE_UUID}
                        BLE-MIDI Characteristic: ${DrumProtocol.BLE_MIDI_CHAR_UUID}

                        [5字节 Note On 示例]
                        80 80 90 26 63  -> 力度 99(0x63) 触发小军鼓(0x26=38)
                        80 80 90 24 78  -> 力度 120(0x78) 触发底鼓/大鼓(0x24=36)

                        [GM 打击乐音符映射表]
                        36(0x24) 大鼓/Kick  | 38(0x26) 军鼓/小鼓 | 42(0x2A) 闭踩镲/鼓边
                        46(0x2E) 开踩镲/小镲 | 48(0x30) 高通鼓    | 45(0x2D) 中通鼓
                        41(0x29) 低通鼓/木鱼 | 49(0x31) 吊镲/大镲 | 51(0x33) 叮叮镲/大锣
                        (其他自定义音符如 0x48 自动触发该鼓槌当前绑定的鼓面音色)
                        """.trimIndent()
                    )
                }
            }
        }
    }
}

@Composable
private fun ProtocolCodeBlock(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioBg)
            .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Text(
            text = text,
            color = TextPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 16.sp
        )
    }
}
