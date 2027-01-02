package dev.omalauncher.ui.settings

import androidx.compose.runtime.mutableStateListOf
import dev.omalauncher.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsPagesTest {
    private val pages = SettingsPage.entries

    @Test fun aNewPageGoesOnTop() {
        val stack = mutableStateListOf(pages[0])
        stack.push(pages[1])
        stack.push(pages[2])
        assertEquals(pages.take(3), stack.toList())
    }

    @Test fun aPageAlreadyOpenComesBackToTheTop() {
        val stack = mutableStateListOf(pages[0], pages[1], pages[2])
        stack.push(pages[1])
        assertEquals(pages.take(2), stack.toList())
    }

    @Test fun closingAPageClosesThoseAboveIt() {
        val stack = mutableStateListOf(pages[0], pages[1], pages[2])
        stack.pop(pages[1])
        assertEquals(pages.take(1), stack.toList())
        stack.pop(pages[2])
        assertEquals(pages.take(1), stack.toList())
    }
}
