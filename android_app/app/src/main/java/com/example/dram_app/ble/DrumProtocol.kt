package com.example.dram_app.ble

import com.example.dram_app.model.BatteryTier
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickSensitivity
import com.example.dram_app.model.VelocityLevel
import java.util.UUID

/**
 * Dual-Protocol BLE Specification:
 *
 * 1) Group 6 MicroPython / ESP32-C3 BLE GATT Drum Service (matches hardware firmware):
 *    - Service UUID:        12345678-1234-5678-1234-56789abcdef0
 *    - Drum Event (Notify): 12345678-1234-5678-1234-56789abcdef1
 *        6-byte payload (<BBBHB):
 *          Byte 0: Protocol Version (0x01)
 *          Byte 1: Event Type (0x01 = Hit)
 *          Byte 2: Velocity Level (1 = Light, 2 = Medium, 3 = Heavy)
 *          Byte 3..4: Peak Acceleration uint16 LE (unit: 1 mg = 0.001g, e.g. 1250 = 1.25g)
 *          Byte 5: Event Sequence Number (0..255)
 *    - Battery (Read/Notify): 12345678-1234-5678-1234-56789abcdef2
 *        (Also supports standard BLE Battery Service 0x180F / 0x2A19)
 *    - Config (Write):      12345678-1234-5678-1234-56789abcdef3
 *        Byte 0: Sensitivity Level (1 = Low / 1.25x, 2 = Medium / 1.0x, 3 = High / 0.75x)
 *        Byte 1: Role (1 = Left, 2 = Right)
 *
 *    (Legacy 4D524400-0001..0004-4A47-8B10-000000000001 UUIDs are also retained as fallback.)
 *
 * 2) Standard BLE MIDI Protocol (per Teacher's PPT 创意空气鼓原理.pdf):
 *    - Service UUID:        03B80E5A-EDE8-4B33-A751-6CE34EC4C700
 *    - Characteristic UUID: 7772E5DB-3868-4112-A1A9-F2669D106BF3
 *        5-byte payload: [0x80, 0x80, 0x90..0x9F (Note On), note, velocity(0..127)]
 */
object DrumProtocol {
    // Group 6 MicroPython Firmware BLE GATT Service UUIDs
    val GROUP6_SERVICE_UUID: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef0")
    val GROUP6_DRUM_EVENT_UUID: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef1")
    val GROUP6_BATTERY_UUID: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef2")
    val GROUP6_CONFIG_UUID: UUID = UUID.fromString("12345678-1234-5678-1234-56789abcdef3")

    // Legacy Group 6 Draft Service UUIDs (fallback compatibility)
    val LEGACY_GROUP6_SERVICE_UUID: UUID = UUID.fromString("4D524400-0001-4A47-8B10-000000000001")
    val LEGACY_GROUP6_DRUM_EVENT_UUID: UUID = UUID.fromString("4D524400-0002-4A47-8B10-000000000001")
    val LEGACY_GROUP6_BATTERY_UUID: UUID = UUID.fromString("4D524400-0003-4A47-8B10-000000000001")
    val LEGACY_GROUP6_CONFIG_UUID: UUID = UUID.fromString("4D524400-0004-4A47-8B10-000000000001")

    // Standard BLE Battery Service UUIDs (fallback compatibility)
    val STANDARD_BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180F-0000-1000-8000-00805F9B34FB")
    val STANDARD_BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002A19-0000-1000-8000-00805F9B34FB")

    // Standard BLE-MIDI Service UUIDs (Teacher's ESP32 GarageBand compatibility)
    val BLE_MIDI_SERVICE_UUID: UUID = UUID.fromString("03B80E5A-EDE8-4B33-A751-6CE34EC4C700")
    val BLE_MIDI_CHAR_UUID: UUID = UUID.fromString("7772E5DB-3868-4112-A1A9-F2669D106BF3")

    // Standard Client Characteristic Configuration Descriptor (CCCD)
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")

    const val PROTOCOL_VERSION: Byte = 0x01
    const val EVENT_TYPE_HIT: Byte = 0x01
    const val EVENT_TYPE_ZONE_BASE: Int = 0x10
    const val EVENT_TYPE_SELECT_BASE: Int = 0x20
    const val CMD_RECENTER_GYRO: Byte = 0x04

    private val ZONE_ORDER = listOf(
        DrumPadId.KICK,         // 0x10 / 0x20
        DrumPadId.SNARE,        // 0x11 / 0x21
        DrumPadId.HIHAT_CLOSED, // 0x12 / 0x22
        DrumPadId.HIHAT_CLOSED, // 0x13 / 0x23 (compat fallback)
        DrumPadId.TOM_HIGH,     // 0x14 / 0x24
        DrumPadId.TOM_MID,      // 0x15 / 0x25
        DrumPadId.TOM_FLOOR,    // 0x16 / 0x26
        DrumPadId.CRASH,        // 0x17 / 0x27
        DrumPadId.RIDE          // 0x18 / 0x28
    )

    fun eventTypeForPad(padId: DrumPadId?, selectionOnly: Boolean = false): Byte {
        if (padId == null) return EVENT_TYPE_HIT
        val idx = ZONE_ORDER.indexOf(padId)
        val base = if (selectionOnly) EVENT_TYPE_SELECT_BASE else EVENT_TYPE_ZONE_BASE
        return if (idx >= 0) (base + idx).toByte() else EVENT_TYPE_HIT
    }

    fun padForEventType(eventType: Int): DrumPadId? {
        return when (eventType) {
            in EVENT_TYPE_ZONE_BASE until (EVENT_TYPE_ZONE_BASE + ZONE_ORDER.size) ->
                ZONE_ORDER.getOrNull(eventType - EVENT_TYPE_ZONE_BASE)
            in EVENT_TYPE_SELECT_BASE until (EVENT_TYPE_SELECT_BASE + ZONE_ORDER.size) ->
                ZONE_ORDER.getOrNull(eventType - EVENT_TYPE_SELECT_BASE)
            else -> null
        }
    }

    data class Group6DrumPacket(
        val version: Int,
        val eventType: Int,
        val targetPad: DrumPadId?,
        val isSelectionOnly: Boolean,
        val velocityLevel: VelocityLevel,
        val peakAccelG: Float,
        val seqNumber: Int
    )

    data class BleMidiNoteOn(
        val channel: Int,
        val note: Int,
        val velocity: Int,
        val velocityLevel: VelocityLevel,
        val mappedPad: DrumPadId?
    )

    data class BatteryReading(
        val percent: Int,
        val tier: BatteryTier
    )

    data class SequenceAnalysis(
        val isDuplicate: Boolean,
        val droppedCount: Int
    )

    /**
     * Parses a 6-byte Group 6 Drum Event packet.
     * @param peakInMilliG true for MicroPython firmware (12345678-...) where peak is uint16 LE in mg (peak_g * 1000);
     *                     false for legacy 0.01g encoding.
     */
    fun parseGroup6Event(data: ByteArray, peakInMilliG: Boolean = true): Group6DrumPacket? {
        if (data.size < 6) return null
        val version = data[0].toInt() and 0xFF
        val eventType = data[1].toInt() and 0xFF
        val targetPad = padForEventType(eventType)
        val isSelectionOnly = eventType in EVENT_TYPE_SELECT_BASE until (EVENT_TYPE_SELECT_BASE + ZONE_ORDER.size)
        if (eventType != (EVENT_TYPE_HIT.toInt() and 0xFF) && targetPad == null) return null

        val velocityRaw = data[2].toInt() and 0xFF
        val peakLo = data[3].toInt() and 0xFF
        val peakHi = data[4].toInt() and 0xFF
        val peakRaw = peakLo or (peakHi shl 8)
        val peakAccelG = if (peakInMilliG) peakRaw / 1000f else peakRaw / 100f
        val seq = data[5].toInt() and 0xFF

        return Group6DrumPacket(
            version = version,
            eventType = eventType,
            targetPad = targetPad,
            isSelectionOnly = isSelectionOnly,
            velocityLevel = VelocityLevel.fromCode(velocityRaw),
            peakAccelG = peakAccelG.coerceIn(0f, 32f),
            seqNumber = seq
        )
    }

    /**
     * Encodes a 6-byte Group 6 Drum Event packet (used by unit tests & virtual stick simulator).
     */
    fun buildGroup6EventPacket(
        velocityLevel: VelocityLevel,
        peakAccelG: Float,
        seqNumber: Int,
        peakInMilliG: Boolean = true,
        targetPad: DrumPadId? = null
    ): ByteArray {
        val scale = if (peakInMilliG) 1000f else 100f
        val peakQuantized = (peakAccelG * scale).toInt().coerceIn(0, 65535)
        return byteArrayOf(
            PROTOCOL_VERSION,
            eventTypeForPad(targetPad),
            velocityLevel.code.toByte(),
            (peakQuantized and 0xFF).toByte(),
            ((peakQuantized shr 8) and 0xFF).toByte(),
            (seqNumber and 0xFF).toByte()
        )
    }

    /**
     * Parses a standard BLE-MIDI packet (e.g. [0x80, 0x80, 0x90, 0x26, 0x63]).
     * Supports multiple Note-On events packed in one notification.
     */
    fun parseBleMidiPacket(data: ByteArray): List<BleMidiNoteOn> {
        if (data.size < 5) return emptyList()
        // BLE MIDI header byte must have bit 7 set
        if ((data[0].toInt() and 0x80) == 0) return emptyList()

        val results = mutableListOf<BleMidiNoteOn>()
        var idx = 1
        var runningStatus = 0

        while (idx < data.size) {
            val b = data[idx].toInt() and 0xFF
            // Timestamp byte (bit 7 == 1) followed by status or data
            if ((b and 0x80) != 0) {
                idx++
                if (idx >= data.size) break
            }
            val next = data[idx].toInt() and 0xFF
            val status = if ((next and 0x80) != 0) {
                runningStatus = next
                idx++
                next
            } else {
                runningStatus
            }

            val messageType = status and 0xF0
            val channel = status and 0x0F

            when (messageType) {
                0x90 -> { // Note On
                    if (idx + 1 >= data.size) break
                    val note = data[idx].toInt() and 0x7F
                    val velocity = data[idx + 1].toInt() and 0x7F
                    idx += 2
                    if (velocity > 0) {
                        results.add(
                            BleMidiNoteOn(
                                channel = channel,
                                note = note,
                                velocity = velocity,
                                velocityLevel = VelocityLevel.fromMidiVelocity(velocity),
                                mappedPad = DrumPadId.fromMidiNote(note)
                            )
                        )
                    }
                }
                0x80, 0xA0, 0xB0, 0xE0 -> { // 2-data-byte messages (Note Off, Poly Pressure, CC, Pitch Bend)
                    idx += 2
                }
                0xC0, 0xD0 -> { // 1-data-byte messages (Program Change, Channel Pressure)
                    idx += 1
                }
                else -> {
                    idx++
                }
            }
        }
        return results
    }

    /**
     * Builds a standard 5-byte BLE-MIDI Note On packet matching Teacher's PPT:
     * 80 80 90 <note> <velocity>
     */
    fun buildBleMidiNoteOnPacket(note: Int, velocity: Int, channel: Int = 0): ByteArray {
        return byteArrayOf(
            0x80.toByte(),
            0x80.toByte(),
            (0x90 or (channel and 0x0F)).toByte(),
            (note and 0x7F).toByte(),
            velocity.coerceIn(1, 127).toByte()
        )
    }

    /**
     * Parses Battery Level characteristic.
     * Supports:
     * - 1 byte 0..100 percentage (standard BLE Battery & Group 6)
     * - 2 bytes [tier(1..3), percent(0..100)]
     * - 1 byte 1..3 if encoded strictly as 3-tier code when percent == 1/2/3 is ambiguous:
     *   treat 0..100 directly as percentage, and map <=25 -> LOW, 26..60 -> MEDIUM, >60 -> HIGH.
     */
    fun parseBatteryPayload(data: ByteArray): BatteryReading? {
        if (data.isEmpty()) return null
        return if (data.size >= 2) {
            val tierCode = data[0].toInt() and 0xFF
            val pct = (data[1].toInt() and 0xFF).coerceIn(0, 100)
            val tier = when (tierCode) {
                1 -> BatteryTier.LOW
                2 -> BatteryTier.MEDIUM
                3 -> BatteryTier.HIGH
                else -> BatteryTier.fromPercent(pct)
            }
            BatteryReading(percent = pct, tier = tier)
        } else {
            val raw = data[0].toInt() and 0xFF
            val pct = raw.coerceIn(0, 100)
            BatteryReading(percent = pct, tier = BatteryTier.fromPercent(pct))
        }
    }

    /**
     * Builds a Configuration Write payload sent to Group 6 drumstick.
     * MicroPython firmware reads cfg_data[0] as sensitivity level (1=Low, 2=Medium, 3=High).
     */
    fun buildConfigPacket(
        sensitivity: StickSensitivity,
        hand: StickHand,
        firmwareFormat: Boolean = true
    ): ByteArray {
        return if (firmwareFormat) {
            byteArrayOf(
                sensitivity.code,
                hand.roleByte
            )
        } else {
            byteArrayOf(
                PROTOCOL_VERSION,
                sensitivity.code,
                hand.roleByte,
                0x00
            )
        }
    }

    /**
     * Checks uint8 wrapping sequence number for duplicates and dropped packets.
     */
    fun analyzeSequence(previousSeq: Int?, currentSeq: Int): SequenceAnalysis {
        if (previousSeq == null) return SequenceAnalysis(isDuplicate = false, droppedCount = 0)
        val delta = (currentSeq - previousSeq) and 0xFF
        return when {
            delta == 0 -> SequenceAnalysis(isDuplicate = true, droppedCount = 0)
            delta == 1 -> SequenceAnalysis(isDuplicate = false, droppedCount = 0)
            delta < 128 -> SequenceAnalysis(isDuplicate = false, droppedCount = delta - 1)
            else -> SequenceAnalysis(isDuplicate = true, droppedCount = 0) // out-of-order late duplicate
        }
    }

    fun toHexString(bytes: ByteArray): String =
        bytes.joinToString(" ") { "%02X".format(it) }
}
