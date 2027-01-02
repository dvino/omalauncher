package dev.omalauncher.widgets.runtime

data class BudBattery(val level: Int, val charging: Boolean)

data class EarbudReading(
    val left: BudBattery? = null,
    val right: BudBattery? = null,
    val case: BudBattery? = null,
)

internal object SoundcoreBatteryCodec {
    val FROM_HEADER = byteArrayOf(0x09, 0xFF.toByte(), 0x00, 0x00, 0x01)
    val STATE_REQUEST = byteArrayOf(0x08, 0xEE.toByte(), 0x00, 0x00, 0x00, 0x01, 0x01, 0x0A, 0x00, 0x02)
    const val COMMAND_STATE = 0x0101
    const val COMMAND_BATTERY = 0x0103

    fun checksum(bytes: ByteArray, count: Int): Int {
        var sum = 0
        for (i in 0 until count) sum += bytes[i].toInt() and 0xFF
        return sum and 0xFF
    }

    class Parser {
        private var pending = ByteArray(0)

        fun feed(chunk: ByteArray): List<Pair<Int, ByteArray>> {
            var buf = pending + chunk
            val out = ArrayList<Pair<Int, ByteArray>>()
            while (true) {
                val start = indexOf(buf, FROM_HEADER)
                if (start < 0) {
                    val keep = minOf(buf.size, FROM_HEADER.size - 1)
                    buf = buf.copyOfRange(buf.size - keep, buf.size)
                    break
                }
                if (start > 0) buf = buf.copyOfRange(start, buf.size)
                if (buf.size < 9) break
                val total = (buf[7].toInt() and 0xFF) or ((buf[8].toInt() and 0xFF) shl 8)
                if (total < 10) {
                    buf = buf.copyOfRange(1, buf.size)
                    continue
                }
                if (buf.size < total) break
                if (checksum(buf, total - 1) == (buf[total - 1].toInt() and 0xFF)) {
                    val command = ((buf[5].toInt() and 0xFF) shl 8) or (buf[6].toInt() and 0xFF)
                    out.add(command to buf.copyOfRange(9, total - 1))
                    buf = buf.copyOfRange(total, buf.size)
                } else {
                    buf = buf.copyOfRange(1, buf.size)
                }
            }
            pending = buf
            return out
        }

        private fun indexOf(buf: ByteArray, needle: ByteArray): Int {
            for (i in 0..buf.size - needle.size) {
                var ok = true
                for (j in needle.indices) if (buf[i + j] != needle[j]) { ok = false; break }
                if (ok) return i
            }
            return -1
        }
    }

    fun decodeState(current: EarbudReading, body: ByteArray): EarbudReading {
        val records = HashMap<Int, ByteArray>()
        var i = 0
        while (i + 2 <= body.size) {
            val tag = body[i].toInt() and 0xFF
            val len = body[i + 1].toInt() and 0xFF
            if (i + 2 + len > body.size) break
            records[tag] = body.copyOfRange(i + 2, i + 2 + len)
            i += 2 + len
        }
        return EarbudReading(
            left = tlvBattery(records[3]) ?: current.left,
            right = tlvBattery(records[4]) ?: current.right,
            case = tlvBattery(records[8]) ?: current.case,
        )
    }

    fun decodeBatteryNotice(current: EarbudReading, body: ByteArray): EarbudReading {
        if (body.size < 3) return current
        val flags = if (body.size >= 4) body[3].toInt() and 0xFF else null
        fun pct(at: Int) = (body[at].toInt() and 0xFF).takeIf { it <= 100 }
        val l = pct(0)
        val r = pct(1)
        val c = pct(2)
        return EarbudReading(
            left = if (l != null) BudBattery(l, flags?.let { it and 1 != 0 } ?: current.left?.charging ?: false) else current.left,
            right = if (r != null) BudBattery(r, flags?.let { it and 2 != 0 } ?: current.right?.charging ?: false) else current.right,
            case = if (c != null) BudBattery(c, flags?.let { it and 4 != 0 } ?: current.case?.charging ?: false) else current.case,
        )
    }

    private fun tlvBattery(value: ByteArray?): BudBattery? {
        if (value == null || value.size < 2) return null
        val level = value[1].toInt() and 0xFF
        if (level > 100) return null
        return BudBattery(level, (value[0].toInt() and 0xFF) != 0)
    }
}
