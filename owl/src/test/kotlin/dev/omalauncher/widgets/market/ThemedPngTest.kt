package dev.omalauncher.widgets.market

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import javax.imageio.ImageIO

class ThemedPngTest {
    private val theme = mapOf("background" to 0x102030, "accent" to 0xFF8000)

    private fun chunk(
        type: String,
        data: ByteArray,
    ): ByteArray {
        val body = type.toByteArray(Charsets.ISO_8859_1) + data
        val crc = CRC32().apply { update(body) }.value
        return int(data.size) + body + int(crc.toInt())
    }

    private fun int(n: Int) = ByteArray(4) { (n shr (24 - 8 * it)).toByte() }

    private fun bytes(vararg n: Int) = ByteArray(n.size) { n[it].toByte() }

    private fun names(vararg names: String) = bytes(1, names.size) + names.fold(ByteArray(0)) { all, n -> all + bytes(n.length) + n.toByteArray() }

    private fun png(
        recipes: ByteArray?,
        alphas: ByteArray? = null,
        frameCut: Boolean = false,
    ): ByteArray {
        val pixels = bytes(0, 0, 1, 2)
        val packed = ByteArray(64)
        val length = Deflater().run { setInput(pixels); finish(); deflate(packed) }
        val out = ByteArrayOutputStream()
        out.write(bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        out.write(chunk("IHDR", int(3) + int(1) + bytes(8, 3, 0, 0, 0)))
        out.write(chunk("PLTE", ByteArray(9)))
        recipes?.let { out.write(chunk("owLt", it)) }
        alphas?.let { out.write(chunk("tRNS", it)) }
        if (frameCut) out.write(chunk("owFr", ByteArray(0)))
        out.write(chunk("IDAT", packed.copyOf(length)))
        out.write(chunk("IEND", ByteArray(0)))
        return out.toByteArray()
    }

    private val recipes =
        names("background", "accent") +
            bytes(0, 0, 0, 1, 0, 255) +
            bytes(10, 20, 30, 1, 1, 128) +
            bytes(0, 64, 0, 0)

    private fun pixels(png: ByteArray) = ImageIO.read(ByteArrayInputStream(png)).let { im -> (0 until 3).map { im.getRGB(it, 0) } }

    @Test fun theTableTakesTheThemesColorsAndThePixelsStay() {
        val out = ThemedPng.recolored(png(recipes), theme::get)!!
        assertEquals(listOf(0xFF102030.toInt(), 0xFF8A541E.toInt(), 0xFF004000.toInt()), pixels(out))
    }

    @Test fun aSeeThroughEntryKeepsItsAlpha() {
        val out = ThemedPng.recolored(png(names("accent") + bytes(0, 0, 0, 1, 0, 128) + ByteArray(8), bytes(128)), theme::get)!!
        assertEquals(0x80FF8000.toInt(), pixels(out)[0])
    }

    @Test fun anOrdinaryPictureIsLeftToTheCaller() {
        assertNull(ThemedPng.recolored(png(null), theme::get))
        assertNull(ThemedPng.recolored("not a picture".toByteArray(), theme::get))
    }

    @Test fun aPictureSaysWhenItsFrameWasCutOff() {
        assertTrue(ThemedPng.frameCut(png(recipes, frameCut = true)))
        assertFalse(ThemedPng.frameCut(png(recipes)))
        assertFalse(ThemedPng.frameCut("not a picture".toByteArray()))
        assertEquals(pixels(ThemedPng.recolored(png(recipes), theme::get)!!), pixels(ThemedPng.recolored(png(recipes, frameCut = true), theme::get)!!))
    }

    @Test fun aColorTheThemeLacksOrACutOffChunkGivesNoPicture() {
        assertNull(ThemedPng.recolored(png(names("background", "teal") + recipes.drop(20).toByteArray()), theme::get))
        assertNull(ThemedPng.recolored(png(recipes.copyOf(recipes.size - 3)), theme::get))
        assertNull(ThemedPng.recolored(png(bytes(2) + recipes.drop(1).toByteArray()), theme::get))
    }
}
