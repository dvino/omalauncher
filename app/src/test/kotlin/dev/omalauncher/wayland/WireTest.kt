package dev.omalauncher.wayland

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WireTest {
    private fun Event.words() = ByteBuffer.wrap(bytes, 0, size).order(ByteOrder.LITTLE_ENDIAN)

    private fun Event.args(fds: List<Int> = emptyList()) = Args(words(), ArrayDeque(fds)).also { it.reset(8, size) }

    @Test fun theHeaderNamesTheObjectTheSizeAndTheOpcode() {
        val empty = Event(7, 3)
        assertEquals(8, empty.size)
        assertEquals(7, empty.words().getInt(0))
        assertEquals((8 shl 16) or 3, empty.words().getInt(4))

        val grown = empty.int(1).uint(2)
        assertEquals(16, grown.size)
        assertEquals((16 shl 16) or 3, grown.words().getInt(4))
    }

    @Test fun whatAnEventWritesArgsReadBack() {
        val args = Event(1, 0).int(-5).string("hi").obj(9).fixed(1.5f).string(null).ints(intArrayOf(4, 5)).args()
        assertEquals(-5, args.int())
        assertEquals("hi", args.string())
        assertEquals(9, args.obj())
        assertEquals(384, args.int())
        assertNull(args.string())
        assertEquals(8, args.uint())
        assertEquals(4, args.int())
        assertEquals(5, args.int())
        assertThrows(IllegalArgumentException::class.java) { args.int() }
    }

    @Test fun aStringIsItsLengthWithTheNulThenPaddedToFourBytes() {
        for ((text, padded) in listOf("" to 4, "a" to 4, "abc" to 4, "abcd" to 8, "abcde" to 8)) {
            val event = Event(1, 0).string(text)
            assertEquals(text, 8 + 4 + padded, event.size)
            assertEquals(text, text.length + 1, event.words().getInt(8))
            assertArrayEquals(text, text.toByteArray() + ByteArray(padded - text.length), event.bytes.copyOfRange(12, event.size))
            assertEquals(text, event.args().string())
        }
    }

    @Test fun anEventGrowsPastItsFirstBuffer() {
        val long = "x".repeat(100)
        val args = Event(1, 0).string(long).int(42).args()
        assertEquals(long, args.string())
        assertEquals(42, args.int())
    }

    @Test fun aStringLongerThanItsMessageIsRefused() {
        val tooLong = Event(1, 0).int(64).int(0)
        assertThrows(IllegalArgumentException::class.java) { tooLong.args().string() }
        val negative = Event(1, 0).int(-1)
        assertThrows(IllegalArgumentException::class.java) { negative.args().string() }
    }

    @Test fun fileDescriptorsComeInTheOrderTheyWereSent() {
        val args = Event(1, 0).args(listOf(11, 12))
        assertEquals(11, args.fd())
        assertEquals(12, args.fd())
        assertEquals(-1, args.fd())
    }

    @Test fun anEventClosesTheFileDescriptorItCarries() {
        val event = Event(1, 0).fd(5)
        assertEquals(5, event.fd)
        assertEquals(true, event.closeFd)
        assertEquals(false, Event(1, 0).closeFd)
    }
}
