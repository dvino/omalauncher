package dev.omalauncher.widgets.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EarbudsBatteryTest {
    private fun record(tag: Int, vararg value: Int): ByteArray =
        byteArrayOf(tag.toByte(), value.size.toByte()) + ByteArray(value.size) { value[it].toByte() }

    private fun fromBuds(command: Int, body: ByteArray): ByteArray {
        val total = 10 + body.size
        val frame = ByteArray(total)
        byteArrayOf(0x09, 0xFF.toByte(), 0x00, 0x00, 0x01).copyInto(frame)
        frame[5] = (command shr 8).toByte()
        frame[6] = command.toByte()
        frame[7] = total.toByte()
        frame[8] = (total shr 8).toByte()
        body.copyInto(frame, 9)
        frame[total - 1] = SoundcoreBatteryCodec.checksum(frame, total - 1).toByte()
        return frame
    }

    @Test fun requestStateBytesMatchSoundcoreFrame() {
        val expected = byteArrayOf(0x08, 0xEE.toByte(), 0, 0, 0, 1, 1, 0x0A, 0, 2)
        assertTrue(expected.contentEquals(SoundcoreBatteryCodec.STATE_REQUEST))
    }

    @Test fun tlvStateReadsLeftRightAndCase() {
        val body = record(1, 1) + record(2, 1) + record(3, 1, 48) + record(4, 0, 57) + record(8, 0, 80)
        val packets = SoundcoreBatteryCodec.Parser().feed(fromBuds(SoundcoreBatteryCodec.COMMAND_STATE, body))
        assertEquals(1, packets.size)
        assertEquals(SoundcoreBatteryCodec.COMMAND_STATE, packets[0].first)
        val r = SoundcoreBatteryCodec.decodeState(EarbudReading(), packets[0].second)
        assertEquals(BudBattery(48, true), r.left)
        assertEquals(BudBattery(57, false), r.right)
        assertEquals(BudBattery(80, false), r.case)
    }

    @Test fun parserReassemblesSplitFramesAndSurvivesBadChecksum() {
        val body = record(3, 0, 45) + record(4, 1, 52) + record(8, 1, 70)
        val good = fromBuds(SoundcoreBatteryCodec.COMMAND_STATE, body)
        val bad = good.copyOf().also { it[it.size - 1] = ((it.last().toInt() and 0xFF) + 1).toByte() }
        val stream = byteArrayOf(0x12, 0x34) + bad + good
        val parser = SoundcoreBatteryCodec.Parser()
        val all = ArrayList<Pair<Int, ByteArray>>()
        var i = 0
        while (i < stream.size) {
            val end = minOf(stream.size, i + 3)
            all += parser.feed(stream.copyOfRange(i, end))
            i = end
        }
        assertEquals(1, all.size)
        val r = SoundcoreBatteryCodec.decodeState(EarbudReading(), all[0].second)
        assertEquals(BudBattery(45, false), r.left)
        assertEquals(BudBattery(52, true), r.right)
        assertEquals(BudBattery(70, true), r.case)
    }

    @Test fun batteryNoticeUpdatesLevelsAndChargingBits() {
        val initial = EarbudReading(BudBattery(48, true), BudBattery(57, false), BudBattery(80, false))
        val updated = SoundcoreBatteryCodec.decodeBatteryNotice(initial, byteArrayOf(49, 58, 81, 5))
        assertEquals(BudBattery(49, true), updated.left)
        assertEquals(BudBattery(58, false), updated.right)
        assertEquals(BudBattery(81, true), updated.case)
        val unknown = SoundcoreBatteryCodec.decodeBatteryNotice(updated, byteArrayOf(0xFF.toByte(), 60, 0xFF.toByte(), 0))
        assertEquals(updated.left, unknown.left)
        assertEquals(BudBattery(60, false), unknown.right)
        assertEquals(updated.case, unknown.case)
    }

    @Test fun tlvStopsOnTruncatedRecord() {
        val body = record(3, 0, 44) + byteArrayOf(4, 10, 0)
        val r = SoundcoreBatteryCodec.decodeState(EarbudReading(), body)
        assertEquals(BudBattery(44, false), r.left)
        assertFalse(r.left!!.charging)
        assertEquals(null, r.right)
        assertTrue(SoundcoreBatteryCodec.decodeBatteryNotice(EarbudReading(), byteArrayOf(1, 2)).left == null)
    }
}
