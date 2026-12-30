package com.example.dram_app.model

import java.util.UUID

/**
 * Available GarageBand-style drum kits.
 * Includes Acoustic Rock ("南加风情"), Chinese Percussion ("中国打击乐"), and Electronic 808.
 */
enum class DrumKitType(val displayName: String, val subtitle: String) {
    ACOUSTIC_ROCK("经典架子鼓", "南加风情 · 摇滚套鼓"),
    CHINESE_PERCUSSION("中国打击乐", "民族大鼓 · 锣镲堂鼓"),
    ELECTRONIC_808("电子808鼓机", "电音节奏 · 现代合成")
}

/**
 * 8 percussion slots split symmetrically into Left 4 + Right 4 across all 3 kits.
 */
enum class DrumPadId(val defaultMidiNote: Int) {
    CRASH(49),       // Left Top-Left: Crash Cymbal / 大镲 / 808 Crash
    TOM_HIGH(48),    // Left Top-Right: High Tom / 高音堂鼓 / Synth High Tom
    HIHAT_CLOSED(42),// Left Bottom-Left: Closed Hi-Hat / 鼓边梆子 / Closed 808 Hat
    SNARE(38),       // Left Bottom-Right: Snare / 小堂鼓 / 808 Snare
    TOM_MID(45),     // Right Top-Left: Mid Tom / 中音堂鼓 / Synth Mid Tom
    RIDE(51),        // Right Top-Right: Ride Cymbal / 京剧大锣 / 808 Cowbell
    KICK(36),        // Right Bottom-Left: Bass Kick / 中国大鼓 / 808 Sub Kick
    TOM_FLOOR(41);   // Right Bottom-Right: Floor Tom / 木鱼 / 808 Clap

    companion object {
        fun fromMidiNote(note: Int): DrumPadId? = when (note) {
            35, 36 -> KICK
            38, 40 -> SNARE
            37, 42, 44, 46 -> HIHAT_CLOSED
            48, 50 -> TOM_HIGH
            45, 47 -> TOM_MID
            41, 43 -> TOM_FLOOR
            49, 52, 55, 57 -> CRASH
            51, 53, 59 -> RIDE
            else -> null
        }
    }
}

enum class PadVisualStyle {
    CYMBAL_BRASS,
    DRUM_ACOUSTIC,
    KICK_ACOUSTIC,
    CHINESE_DRUM,
    CHINESE_GONG,
    CHINESE_WOOD,
    ELECTRONIC_PAD
}

data class DrumPadSpec(
    val id: DrumPadId,
    val name: String,
    val shortName: String,
    val midiNote: Int,
    val style: PadVisualStyle,
    val normalizedX: Float,   // 0f..1f horizontal center on stage
    val normalizedY: Float,   // 0f..1f vertical center on stage
    val relativeSize: Float,  // relative diameter multiplier
    val accentHex: Long
)

object DrumKitCatalog {
    fun padsFor(kit: DrumKitType): List<DrumPadSpec> = when (kit) {
        DrumKitType.ACOUSTIC_ROCK -> listOf(
            // Left 4 (2x2)
            DrumPadSpec(DrumPadId.CRASH, "吊镲 Crash", "吊镲", 49, PadVisualStyle.CYMBAL_BRASS, 0.14f, 0.25f, 1.08f, 0xFFE5B84B),
            DrumPadSpec(DrumPadId.TOM_HIGH, "高通鼓 Hi-Tom", "高通", 48, PadVisualStyle.DRUM_ACOUSTIC, 0.37f, 0.28f, 0.92f, 0xFF7FA6C9),
            DrumPadSpec(DrumPadId.HIHAT_CLOSED, "踩镲 Hi-Hat", "踩镲", 42, PadVisualStyle.CYMBAL_BRASS, 0.14f, 0.69f, 0.92f, 0xFFCFA23D),
            DrumPadSpec(DrumPadId.SNARE, "小军鼓 Snare", "军鼓", 38, PadVisualStyle.DRUM_ACOUSTIC, 0.37f, 0.69f, 1.06f, 0xFFE2E8F0),
            // Right 4 (2x2)
            DrumPadSpec(DrumPadId.TOM_MID, "中通鼓 Mid-Tom", "中通", 45, PadVisualStyle.DRUM_ACOUSTIC, 0.63f, 0.28f, 0.96f, 0xFF7FA6C9),
            DrumPadSpec(DrumPadId.RIDE, "叮叮镲 Ride", "叮叮镲", 51, PadVisualStyle.CYMBAL_BRASS, 0.86f, 0.25f, 1.12f, 0xFFE8C05A),
            DrumPadSpec(DrumPadId.KICK, "底鼓 Kick", "大鼓", 36, PadVisualStyle.KICK_ACOUSTIC, 0.63f, 0.70f, 1.24f, 0xFF475569),
            DrumPadSpec(DrumPadId.TOM_FLOOR, "落地通鼓 Floor", "低通", 41, PadVisualStyle.DRUM_ACOUSTIC, 0.86f, 0.69f, 1.08f, 0xFF94A3B8)
        )

        DrumKitType.CHINESE_PERCUSSION -> listOf(
            // Left 4 (2x2)
            DrumPadSpec(DrumPadId.CRASH, "中国大镲", "大镲", 49, PadVisualStyle.CHINESE_GONG, 0.14f, 0.25f, 1.06f, 0xFFE8B93D),
            DrumPadSpec(DrumPadId.TOM_HIGH, "高音堂鼓", "高堂鼓", 48, PadVisualStyle.CHINESE_DRUM, 0.37f, 0.28f, 0.92f, 0xFFD43235),
            DrumPadSpec(DrumPadId.HIHAT_CLOSED, "大鼓鼓边", "鼓边", 42, PadVisualStyle.CHINESE_WOOD, 0.14f, 0.69f, 0.90f, 0xFFB8763C),
            DrumPadSpec(DrumPadId.SNARE, "小堂鼓", "小鼓", 38, PadVisualStyle.CHINESE_DRUM, 0.37f, 0.69f, 1.04f, 0xFFDC3538),
            // Right 4 (2x2)
            DrumPadSpec(DrumPadId.TOM_MID, "中音堂鼓", "中堂鼓", 45, PadVisualStyle.CHINESE_DRUM, 0.63f, 0.28f, 0.96f, 0xFFC8282B),
            DrumPadSpec(DrumPadId.RIDE, "京剧大锣", "大锣", 51, PadVisualStyle.CHINESE_GONG, 0.86f, 0.25f, 1.14f, 0xFFF2C94C),
            DrumPadSpec(DrumPadId.KICK, "中国大鼓", "大鼓", 36, PadVisualStyle.CHINESE_DRUM, 0.63f, 0.70f, 1.26f, 0xFFA61B1E),
            DrumPadSpec(DrumPadId.TOM_FLOOR, "寺庙木鱼", "木鱼", 41, PadVisualStyle.CHINESE_WOOD, 0.86f, 0.69f, 1.00f, 0xFFA46330)
        )

        DrumKitType.ELECTRONIC_808 -> listOf(
            // Left 4 (2x2)
            DrumPadSpec(DrumPadId.CRASH, "Synth Crash", "CRASH", 49, PadVisualStyle.ELECTRONIC_PAD, 0.14f, 0.27f, 1.02f, 0xFF38BDF8),
            DrumPadSpec(DrumPadId.TOM_HIGH, "808 Hi Tom", "HI TOM", 48, PadVisualStyle.ELECTRONIC_PAD, 0.37f, 0.27f, 1.02f, 0xFFA78BFA),
            DrumPadSpec(DrumPadId.HIHAT_CLOSED, "Closed Hat", "HI-HAT", 42, PadVisualStyle.ELECTRONIC_PAD, 0.14f, 0.69f, 1.02f, 0xFF22D3EE),
            DrumPadSpec(DrumPadId.SNARE, "808 Snare", "SNARE", 38, PadVisualStyle.ELECTRONIC_PAD, 0.37f, 0.69f, 1.08f, 0xFFF43F5E),
            // Right 4 (2x2)
            DrumPadSpec(DrumPadId.TOM_MID, "808 Mid Tom", "MID TOM", 45, PadVisualStyle.ELECTRONIC_PAD, 0.63f, 0.27f, 1.02f, 0xFFC084FC),
            DrumPadSpec(DrumPadId.RIDE, "808 Cowbell", "COWBELL", 51, PadVisualStyle.ELECTRONIC_PAD, 0.86f, 0.27f, 1.02f, 0xFFFACC15),
            DrumPadSpec(DrumPadId.KICK, "808 Sub Kick", "SUB KICK", 36, PadVisualStyle.ELECTRONIC_PAD, 0.63f, 0.69f, 1.12f, 0xFFFB923C),
            DrumPadSpec(DrumPadId.TOM_FLOOR, "808 Clap", "CLAP", 41, PadVisualStyle.ELECTRONIC_PAD, 0.86f, 0.69f, 1.02f, 0xFFE879F9)
        )
    }

    fun padName(kit: DrumKitType, padId: DrumPadId): String =
        padsFor(kit).firstOrNull { it.id == padId }?.name ?: padId.name
}

/**
 * 3-level velocity mapping per Group 6 design proposal Section 5.4:
 * Level 1 = Light (~35%), Level 2 = Medium (~65%), Level 3 = Heavy (100%).
 */
enum class VelocityLevel(val code: Int, val label: String, val defaultGain: Float) {
    LIGHT(1, "轻敲", 0.16f),
    MEDIUM(2, "中敲", 0.52f),
    HEAVY(3, "重敲", 1.20f);

    companion object {
        fun fromCode(code: Int): VelocityLevel = when {
            code <= 1 -> LIGHT
            code == 2 -> MEDIUM
            else -> HEAVY
        }

        fun fromMidiVelocity(velocity: Int): VelocityLevel = when {
            velocity < 48 -> LIGHT
            velocity < 92 -> MEDIUM
            else -> HEAVY
        }
    }
}

enum class StickHand(val label: String, val shortCode: String, val roleByte: Byte) {
    LEFT("左手鼓槌", "L", 0x01),
    RIGHT("右手鼓槌", "R", 0x02);

    fun allowedPads(): List<DrumPadId> = when (this) {
        LEFT -> listOf(DrumPadId.CRASH, DrumPadId.TOM_HIGH, DrumPadId.HIHAT_CLOSED, DrumPadId.SNARE)
        RIGHT -> listOf(DrumPadId.TOM_MID, DrumPadId.RIDE, DrumPadId.KICK, DrumPadId.TOM_FLOOR)
    }

    fun ownsPad(padId: DrumPadId): Boolean = padId in allowedPads()
}

enum class StickConnectionState(val label: String) {
    UNBOUND("未绑定"),
    DISCOVERED("已发现(开机)"),
    CONNECTING("连接中..."),
    CONNECTED("已连接"),
    DISCONNECTED("已断开")
}

enum class BleProtocolType(val label: String) {
    UNKNOWN("自动识别"),
    GROUP6_GATT("第六组GATT"),
    BLE_MIDI("BLE-MIDI")
}

enum class BatteryTier(val level: Int, val label: String) {
    UNKNOWN(0, "--"),
    LOW(1, "低电量"),
    MEDIUM(2, "中电量"),
    HIGH(3, "高电量");

    companion object {
        fun fromPercent(percent: Int?): BatteryTier = when {
            percent == null -> UNKNOWN
            percent <= 25 -> LOW
            percent <= 60 -> MEDIUM
            else -> HIGH
        }
    }
}

enum class StickSensitivity(val code: Byte, val label: String) {
    LOW(0x01, "低灵敏度"),
    MEDIUM(0x02, "标准"),
    HIGH(0x03, "高灵敏度")
}

data class DiscoveredBleDevice(
    val address: String,
    val name: String,
    val rssi: Int,
    val protocolHint: BleProtocolType,
    val lastSeenMs: Long
)

data class StickState(
    val hand: StickHand,
    val deviceAddress: String? = null,
    val deviceName: String? = null,
    val connectionState: StickConnectionState = StickConnectionState.UNBOUND,
    val protocolType: BleProtocolType = BleProtocolType.UNKNOWN,
    val batteryPercent: Int? = null,
    val batteryTier: BatteryTier = BatteryTier.UNKNOWN,
    val assignedPadId: DrumPadId = if (hand == StickHand.LEFT) DrumPadId.SNARE else DrumPadId.KICK,
    val sensitivity: StickSensitivity = StickSensitivity.MEDIUM,
    val rssi: Int? = null,
    val lastPeakAccelG: Float = 0f,
    val lastSeq: Int? = null,
    val totalHits: Int = 0,
    val droppedPackets: Int = 0,
    val duplicatePackets: Int = 0,
    val lastHitTimestampMs: Long = 0L,
    val isSimulated: Boolean = false
) {
    val isLowBattery: Boolean
        get() = batteryTier == BatteryTier.LOW
}

enum class HitSource(val label: String) {
    TOUCH("触屏"),
    LEFT_STICK("左手鼓槌"),
    RIGHT_STICK("右手鼓槌"),
    LOOP_PLAYBACK("回放"),
    GROOVE("伴奏")
}

data class DrumHitEvent(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long,
    val source: HitSource,
    val padId: DrumPadId,
    val velocityLevel: VelocityLevel,
    val gain: Float,
    val peakAccelG: Float? = null,
    val seqNumber: Int? = null,
    val appLatencyMs: Float = 0f,
    val protocolLabel: String = ""
)

data class RecordedNote(
    val timeOffsetMs: Long,
    val padId: DrumPadId,
    val velocityLevel: VelocityLevel,
    val gain: Float,
    val source: HitSource
)

data class GrooveStepHit(
    val stepIndex: Int, // 0..15 for 16th notes in 1 bar
    val padId: DrumPadId,
    val velocityLevel: VelocityLevel
)

data class BackingGroove(
    val id: String,
    val name: String,
    val defaultBpm: Int,
    val hits: List<GrooveStepHit>
)

object PresetGrooves {
    val all: List<BackingGroove> = listOf(
        BackingGroove(
            id = "rock",
            name = "经典摇滚 Rock",
            defaultBpm = 112,
            hits = listOf(
                GrooveStepHit(0, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(0, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(2, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(4, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(4, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(6, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(8, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(8, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(10, DrumPadId.KICK, VelocityLevel.MEDIUM),
                GrooveStepHit(10, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(12, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(12, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(14, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM)
            )
        ),
        BackingGroove(
            id = "pop",
            name = "轻快流行 Pop",
            defaultBpm = 104,
            hits = listOf(
                GrooveStepHit(0, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(0, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(2, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(4, DrumPadId.SNARE, VelocityLevel.MEDIUM),
                GrooveStepHit(4, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(6, DrumPadId.KICK, VelocityLevel.MEDIUM),
                GrooveStepHit(6, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(8, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(10, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(10, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(12, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(12, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(14, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT)
            )
        ),
        BackingGroove(
            id = "chinese_festival",
            name = "喜庆锣鼓 Folk",
            defaultBpm = 124,
            hits = listOf(
                GrooveStepHit(0, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(0, DrumPadId.CRASH, VelocityLevel.MEDIUM),
                GrooveStepHit(2, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(4, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(6, DrumPadId.TOM_HIGH, VelocityLevel.MEDIUM),
                GrooveStepHit(8, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(10, DrumPadId.TOM_MID, VelocityLevel.MEDIUM),
                GrooveStepHit(12, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(12, DrumPadId.RIDE, VelocityLevel.MEDIUM),
                GrooveStepHit(14, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT)
            )
        ),
        BackingGroove(
            id = "funk",
            name = "律动放克 Funk",
            defaultBpm = 98,
            hits = listOf(
                GrooveStepHit(0, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(0, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(2, DrumPadId.HIHAT_CLOSED, VelocityLevel.LIGHT),
                GrooveStepHit(3, DrumPadId.SNARE, VelocityLevel.LIGHT),
                GrooveStepHit(4, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(6, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM),
                GrooveStepHit(7, DrumPadId.KICK, VelocityLevel.MEDIUM),
                GrooveStepHit(9, DrumPadId.SNARE, VelocityLevel.LIGHT),
                GrooveStepHit(10, DrumPadId.KICK, VelocityLevel.HEAVY),
                GrooveStepHit(12, DrumPadId.SNARE, VelocityLevel.HEAVY),
                GrooveStepHit(14, DrumPadId.HIHAT_CLOSED, VelocityLevel.MEDIUM)
            )
        )
    )
}

data class VelocityGainConfig(
    val lightGain: Float = VelocityLevel.LIGHT.defaultGain,
    val mediumGain: Float = VelocityLevel.MEDIUM.defaultGain,
    val heavyGain: Float = VelocityLevel.HEAVY.defaultGain
) {
    fun gainFor(level: VelocityLevel): Float = when (level) {
        VelocityLevel.LIGHT -> lightGain
        VelocityLevel.MEDIUM -> mediumGain
        VelocityLevel.HEAVY -> heavyGain
    }
}

/**
 * Course verification / Section 7 test state.
 */
data class DiagnosticsState(
    val hitTestActive: Boolean = false,
    val hitTestTarget: Int = 50,
    val hitTestCount: Int = 0,
    val falseTriggerActive: Boolean = false,
    val falseTriggerSecondsLeft: Int = 60,
    val falseTriggerCount: Int = 0,
    val lightHitCount: Int = 0,
    val mediumHitCount: Int = 0,
    val heavyHitCount: Int = 0,
    val recentAppLatenciesMs: List<Float> = emptyList(),
    val recentEvents: List<DrumHitEvent> = emptyList()
) {
    val avgAppLatencyMs: Float
        get() = if (recentAppLatenciesMs.isEmpty()) 0f else recentAppLatenciesMs.average().toFloat()

    val maxAppLatencyMs: Float
        get() = recentAppLatenciesMs.maxOrNull() ?: 0f
}
