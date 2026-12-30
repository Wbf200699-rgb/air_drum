package com.example.dram_app

import com.example.dram_app.audio.DrumSampleSynthesizer
import com.example.dram_app.ble.DrumProtocol
import com.example.dram_app.model.BatteryTier
import com.example.dram_app.model.DrumKitType
import com.example.dram_app.model.DrumPadId
import com.example.dram_app.model.StickHand
import com.example.dram_app.model.StickSensitivity
import com.example.dram_app.model.VelocityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DrumProtocolTest {

    @Test
    fun group6PacketRoundTrip() {
        // Test milli-g firmware encoding (e.g. light hit 1.25g = 1250 mg, heavy 7.42g = 7420 mg)
        val lightBytes = DrumProtocol.buildGroup6EventPacket(
            velocityLevel = VelocityLevel.LIGHT,
            peakAccelG = 1.25f,
            seqNumber = 1,
            peakInMilliG = true
        )
        val parsedLight = DrumProtocol.parseGroup6Event(lightBytes, peakInMilliG = true)
        assertNotNull(parsedLight)
        assertEquals(1.25f, parsedLight!!.peakAccelG, 0.005f)
        assertEquals(VelocityLevel.LIGHT, parsedLight.velocityLevel)

        val bytes = DrumProtocol.buildGroup6EventPacket(
            velocityLevel = VelocityLevel.HEAVY,
            peakAccelG = 7.42f,
            seqNumber = 255,
            peakInMilliG = true
        )
        assertEquals(6, bytes.size)
        val parsed = DrumProtocol.parseGroup6Event(bytes, peakInMilliG = true)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.version)
        assertEquals(1, parsed.eventType)
        assertEquals(null, parsed.targetPad)
        assertEquals(VelocityLevel.HEAVY, parsed.velocityLevel)
        assertEquals(7.42f, parsed.peakAccelG, 0.005f)
        assertEquals(255, parsed.seqNumber)

        // Test Gyro Directional Zone event types (0x10..0x18)
        val crashPacket = DrumProtocol.buildGroup6EventPacket(
            velocityLevel = VelocityLevel.MEDIUM,
            peakAccelG = 3.20f,
            seqNumber = 42,
            peakInMilliG = true,
            targetPad = DrumPadId.CRASH
        )
        val parsedCrash = DrumProtocol.parseGroup6Event(crashPacket, peakInMilliG = true)
        assertNotNull(parsedCrash)
        assertEquals(DrumPadId.CRASH, parsedCrash!!.targetPad)
        assertFalse(parsedCrash.isSelectionOnly)
        assertEquals(VelocityLevel.MEDIUM, parsedCrash.velocityLevel)

        // Test adjacent-step selection packet (0x20..0x28)
        val selectByte = DrumProtocol.eventTypeForPad(DrumPadId.RIDE, selectionOnly = true)
        val selectPacket = byteArrayOf(0x01, selectByte, 0x01, 0x00, 0x00, 0x07)
        val parsedSelect = DrumProtocol.parseGroup6Event(selectPacket, peakInMilliG = true)
        assertNotNull(parsedSelect)
        assertEquals(DrumPadId.RIDE, parsedSelect!!.targetPad)
        assertTrue(parsedSelect.isSelectionOnly)
    }

    @Test
    fun sequenceWrapDropAndDuplicateDetection() {
        // Normal increment with uint8 wraparound 255 -> 0
        val wrap = DrumProtocol.analyzeSequence(255, 0)
        assertFalse(wrap.isDuplicate)
        assertEquals(0, wrap.droppedCount)

        // Duplicate sequence
        val dup = DrumProtocol.analyzeSequence(10, 10)
        assertTrue(dup.isDuplicate)
        assertEquals(0, dup.droppedCount)

        // Dropped 2 packets (10 -> 13 means 11 and 12 dropped)
        val drop = DrumProtocol.analyzeSequence(10, 13)
        assertFalse(drop.isDuplicate)
        assertEquals(2, drop.droppedCount)
    }

    @Test
    fun bleMidiTeacherFormatParsing() {
        // Teacher's PPT example: 80 80 90 26 63 (Snare, velocity 99)
        val snarePacket = DrumProtocol.buildBleMidiNoteOnPacket(note = 38, velocity = 99)
        val parsed = DrumProtocol.parseBleMidiPacket(snarePacket)
        assertEquals(1, parsed.size)
        assertEquals(38, parsed[0].note)
        assertEquals(99, parsed[0].velocity)
        assertEquals(VelocityLevel.HEAVY, parsed[0].velocityLevel)
        assertEquals(DrumPadId.SNARE, parsed[0].mappedPad)

        // Note Off (80 80 80 48 00) should produce zero Note-On hits
        val noteOff = byteArrayOf(0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x48, 0x00)
        assertTrue(DrumProtocol.parseBleMidiPacket(noteOff).isEmpty())
    }

    @Test
    fun batteryThreeTierMappingAndConfigPacket() {
        val low = DrumProtocol.parseBatteryPayload(byteArrayOf(18))!!
        assertEquals(BatteryTier.LOW, low.tier)

        val med = DrumProtocol.parseBatteryPayload(byteArrayOf(50))!!
        assertEquals(BatteryTier.MEDIUM, med.tier)

        val high = DrumProtocol.parseBatteryPayload(byteArrayOf(88))!!
        assertEquals(BatteryTier.HIGH, high.tier)

        val cfg = DrumProtocol.buildConfigPacket(StickSensitivity.HIGH, StickHand.LEFT, firmwareFormat = true)
        assertEquals(2, cfg.size)
        assertEquals(0x03.toByte(), cfg[0])
        assertEquals(0x01.toByte(), cfg[1])
    }

    @Test
    fun synthesizerGeneratesCleanNormalizedBanks() {
        assertEquals(8, DrumPadId.entries.size)
        assertEquals(4, StickHand.LEFT.allowedPads().size)
        assertEquals(4, StickHand.RIGHT.allowedPads().size)
        assertTrue(StickHand.LEFT.ownsPad(DrumPadId.SNARE))
        assertFalse(StickHand.LEFT.ownsPad(DrumPadId.KICK))
        assertTrue(StickHand.RIGHT.ownsPad(DrumPadId.KICK))
        assertFalse(StickHand.RIGHT.ownsPad(DrumPadId.SNARE))

        for (kit in DrumKitType.entries) {
            val bank = DrumSampleSynthesizer.generateKitBank(kit)
            assertEquals(DrumPadId.entries.size, bank.size)
            for ((_, velMap) in bank) {
                assertEquals(3, velMap.size)
                for ((_, pcm) in velMap) {
                    assertTrue(pcm.size > 1000)
                    var peak = 0f
                    for (sample in pcm) {
                        assertFalse(sample.isNaN())
                        assertFalse(sample.isInfinite())
                        val a = abs(sample)
                        if (a > peak) peak = a
                    }
                    assertTrue("Expected audible peak > 0.5", peak > 0.5f)
                    assertTrue("Expected normalized peak <= 1.0", peak <= 1.0f)
                }
            }
        }
    }
}
