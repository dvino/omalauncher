package dev.omalauncher.widgets.market

import java.util.zip.CRC32

object ThemedPng {
    const val THEME = "themed"

    const val LIGHT_THEME = "themed-light"

    private const val RECIPES = "owLt"

    private const val FRAME_CUT = "owFr"

    private const val VERSION = 1

    private val SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    private class Chunk(
        val type: String,
        val start: Int,
        val length: Int,
    )

    fun recolored(
        png: ByteArray,
        rgbOf: (String) -> Int?,
    ): ByteArray? {
        val chunks = chunks(png) ?: return null
        val recipes = chunks.firstOrNull { it.type == RECIPES } ?: return null
        val table = chunks.firstOrNull { it.type == "PLTE" } ?: return null
        val alphas = chunks.firstOrNull { it.type == "tRNS" }
        val colors = colors(png, recipes, alphas, table.length / 3, rgbOf) ?: return null
        val out = png.copyOf()
        colors.copyInto(out, table.start)
        val crc = CRC32().apply { update(out, table.start - 4, table.length + 4) }.value
        for (n in 0 until 4) out[table.start + table.length + n] = (crc shr (24 - 8 * n)).toByte()
        return out
    }

    fun frameCut(png: ByteArray): Boolean = chunks(png)?.any { it.type == FRAME_CUT } == true

    private fun chunks(png: ByteArray): List<Chunk>? {
        if (png.size < SIGNATURE.size || !png.copyOf(SIGNATURE.size).contentEquals(SIGNATURE)) return null
        val out = ArrayList<Chunk>()
        var at = SIGNATURE.size
        while (at + 12 <= png.size) {
            val length = (0 until 4).fold(0L) { n, i -> (n shl 8) or (png[at + i].toLong() and 0xFF) }
            if (length > png.size - at - 12) return null
            out += Chunk(String(png, at + 4, 4, Charsets.ISO_8859_1), at + 8, length.toInt())
            at += 12 + length.toInt()
        }
        return out
    }

    private fun colors(
        png: ByteArray,
        recipes: Chunk,
        alphas: Chunk?,
        entries: Int,
        rgbOf: (String) -> Int?,
    ): ByteArray? {
        val end = recipes.start + recipes.length
        var at = recipes.start

        fun next(): Int? = if (at < end) png[at++].toInt() and 0xFF else null

        if (next() != VERSION) return null
        val named = ArrayList<Int>()
        repeat(next() ?: return null) {
            val length = next() ?: return null
            if (at + length > end) return null
            named += rgbOf(String(png, at, length, Charsets.US_ASCII)) ?: return null
            at += length
        }
        val out = ByteArray(entries * 3)
        for (entry in 0 until entries) {
            val sum = DoubleArray(3) { next()?.toDouble() ?: return null }
            repeat(next() ?: return null) {
                val rgb = named.getOrNull(next() ?: return null) ?: return null
                val share = (next() ?: return null) / 255.0
                for (c in 0 until 3) sum[c] += share * ((rgb shr (16 - 8 * c)) and 0xFF)
            }
            val alpha = if (alphas != null && entry < alphas.length) png[alphas.start + entry].toInt() and 0xFF else 255
            for (c in 0 until 3) out[entry * 3 + c] = if (alpha == 0) 0 else (sum[c] * 255 / alpha + 0.5).toInt().coerceIn(0, 255).toByte()
        }
        return out
    }
}
