package dev.omalauncher.theme

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class TarballTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun tarball(vararg files: Pair<String, Int>) =
        ByteArrayOutputStream().also { bytes ->
            TarArchiveOutputStream(GZIPOutputStream(bytes)).use { tar ->
                for ((name, megabytes) in files) {
                    val content = ByteArray(megabytes shl 20)
                    tar.putArchiveEntry(TarArchiveEntry("theme-main/$name").apply { size = content.size.toLong() })
                    tar.write(content)
                    tar.closeArchiveEntry()
                }
            }
        }.toByteArray().let(::ByteArrayInputStream)

    @Test
    fun filesThatAreSkippedDontCountTowardTheLimit() {
        unpack(tarball("backgrounds/intros/a.mp4" to 5, "backgrounds/b.png" to 1), folder.root, 2) { "intros" !in it }
        assertEquals(listOf("b.png"), folder.root.resolve("backgrounds").list()!!.toList())
    }

    @Test
    fun aFileThatLeadsOutOfTheFolderIsLeftOut() {
        val into = folder.newFolder("theme")
        unpack(tarball("../evil.png" to 0, "a/../../evil.png" to 0, "ok.png" to 0), into, 1) { true }
        assertEquals(listOf("theme"), folder.root.list()!!.toList())
        assertEquals(listOf("ok.png"), into.list()!!.toList())
    }

    @Test
    fun aThemeOverTheLimitIsRefused() {
        assertThrows(IllegalStateException::class.java) {
            unpack(tarball("backgrounds/a.png" to 2, "backgrounds/b.png" to 2), folder.root, 3) { true }
        }
    }
}
