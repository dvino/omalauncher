package dev.omalauncher.ui.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class LongIntMapTest {
    @Test fun aKeyItDoesntHoldIsMinusOne() {
        val map = LongIntMap()
        assertEquals(-1, map[0L])
        assertEquals(-1, map[42L])
    }

    @Test fun holdsZeroAndNegativeKeys() {
        val map = LongIntMap()
        map[0L] = 7
        map[-1L] = 8
        map[Long.MIN_VALUE] = 9
        assertEquals(7, map[0L])
        assertEquals(8, map[-1L])
        assertEquals(9, map[Long.MIN_VALUE])
    }

    @Test fun aSecondValueReplacesTheFirst() {
        val map = LongIntMap()
        map[5L] = 1
        map[5L] = 2
        assertEquals(2, map[5L])
    }

    @Test fun keepsEveryValueWhileItGrows() {
        val map = LongIntMap()
        val keys = (0 until 5000).map { it * 0x1_0000_0001L }
        keys.forEachIndexed { i, key -> map[key] = i }
        keys.forEachIndexed { i, key -> assertEquals(i, map[key]) }
        assertEquals(-1, map[3L])
    }

    @Test fun isEmptyAfterClearAndTakesKeysAgain() {
        val map = LongIntMap()
        for (key in 0L until 1000L) map[key] = key.toInt()
        map.clear()
        for (key in 0L until 1000L) assertEquals(-1, map[key])
        map[3L] = 30
        assertEquals(30, map[3L])
    }
}
