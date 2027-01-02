package dev.omalauncher.system

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class StreamsTest {
    private val bytes = ByteArray(20_000) { it.toByte() }

    private class OneByteAtATime(
        private val from: InputStream,
    ) : InputStream() {
        override fun read() = from.read()

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ) = from.read(b, off, minOf(len, 1))
    }

    @Test fun readsNoMoreThanTheLimit() {
        assertArrayEquals(bytes.copyOf(100), ByteArrayInputStream(bytes).readUpTo(100))
        assertArrayEquals(bytes.copyOf(10_000), ByteArrayInputStream(bytes).readUpTo(10_000))
        assertArrayEquals(bytes, ByteArrayInputStream(bytes).readUpTo(bytes.size))
        assertEquals(0, ByteArrayInputStream(bytes).readUpTo(0).size)
    }

    @Test fun aShortStreamGivesWhatItHas() {
        assertArrayEquals(bytes, ByteArrayInputStream(bytes).readUpTo(1 shl 20))
    }

    @Test fun keepsReadingAStreamThatGivesLittleAtATime() {
        assertArrayEquals(bytes.copyOf(300), OneByteAtATime(ByteArrayInputStream(bytes)).readUpTo(300))
    }

    @Test fun countsWhatWasReadAndNotTheEnd() {
        val seen = mutableListOf<Long>()
        val counting = CountingInputStream(ByteArrayInputStream(ByteArray(10)), seen::add)
        counting.read()
        counting.read(ByteArray(4))
        counting.read(ByteArray(100))
        counting.read(ByteArray(100))
        counting.read()
        assertEquals(10L, counting.count)
        assertEquals(listOf(1L, 5L, 10L), seen)
    }
}
