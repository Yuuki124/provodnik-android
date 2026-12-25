package com.provodnik.app

import com.provodnik.app.data.FileKind
import com.provodnik.app.data.FileItem
import com.provodnik.app.data.SortKey
import com.provodnik.app.data.fileKind
import com.provodnik.app.data.formatBytes
import com.provodnik.app.data.joinRemotePath
import com.provodnik.app.data.normalizeBasePath
import com.provodnik.app.data.sanitizeDownloadName
import com.provodnik.app.data.sortFileItems
import com.provodnik.app.data.uniqueNameIn
import com.provodnik.app.data.validateFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

private data class TestItem(
    override val name: String,
    override val isDir: Boolean,
    override val size: Long,
    override val lastModified: Long,
    override val kind: FileKind,
) : FileItem

class FormatsTest {

    @Test
    fun formatBytes_usesRussianUnits() {
        assertEquals("0 Б", formatBytes(0))
        assertEquals("1023 Б", formatBytes(1023))
        assertEquals("1 КБ", formatBytes(1024))
        assertEquals("1,5 КБ", formatBytes(1536))
        assertEquals("146 КБ", formatBytes(150_000))
        assertEquals("1 МБ", formatBytes(1024L * 1024L))
        assertEquals("1,5 МБ", formatBytes(1024L * 1024L + 512L * 1024L))
        assertEquals("1 ГБ", formatBytes(1024L * 1024L * 1024L))
        assertEquals("—", formatBytes(-1))
    }

    @Test
    fun fileKind_detectsByExtension() {
        assertEquals(FileKind.FOLDER, fileKind("Музыка", true))
        assertEquals(FileKind.IMAGE, fileKind("photo.JPG", false))
        assertEquals(FileKind.VIDEO, fileKind("clip.mp4", false))
        assertEquals(FileKind.AUDIO, fileKind("song.flac", false))
        assertEquals(FileKind.PDF, fileKind("document.pdf", false))
        assertEquals(FileKind.ARCHIVE, fileKind("backup.zip", false))
        assertEquals(FileKind.APK, fileKind("app.apk", false))
        assertEquals(FileKind.SPREADSHEET, fileKind("table.xlsx", false))
        assertEquals(FileKind.TEXT, fileKind("notes.txt", false))
        assertEquals(FileKind.OTHER, fileKind("file.unknown", false))
        assertEquals(FileKind.IMAGE, fileKind("без расширения", false, "image/png"))
    }

    @Test
    fun validateFileName_rejectsUnsafeNames() {
        assertNotNull(validateFileName(""))
        assertNotNull(validateFileName("   "))
        assertNotNull(validateFileName("."))
        assertNotNull(validateFileName(".."))
        assertNotNull(validateFileName("a/b.txt"))
        assertNotNull(validateFileName("a\\b.txt"))
        assertNull(validateFileName("Отчёт за 2026 год.pdf"))
        assertNull(validateFileName("notes.txt"))
    }

    @Test
    fun uniqueNameIn_addsNumberBeforeExtension() {
        val dir = Files.createTempDirectory("provodnik-test").toFile()
        try {
            File(dir, "file.txt").writeText("a")
            assertEquals("file (1).txt", uniqueNameIn(dir, "file.txt"))
            File(dir, "file (1).txt").writeText("b")
            assertEquals("file (2).txt", uniqueNameIn(dir, "file.txt"))
            assertEquals("new.txt", uniqueNameIn(dir, "new.txt"))
            File(dir, "folder").mkdirs()
            assertEquals("folder (1)", uniqueNameIn(dir, "folder"))
            File(dir, ".env").writeText("x")
            assertEquals(".env (1)", uniqueNameIn(dir, ".env"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun sanitizeDownloadName_stripsPathAndForbiddenChars() {
        assertEquals("report_1_.pdf", sanitizeDownloadName("C:\\temp\\report:1?.pdf"))
        assertEquals("photo.jpg", sanitizeDownloadName("DCIM/photo.jpg"))
        assertEquals("file.bin", sanitizeDownloadName("   "))
    }

    @Test
    fun remotePathHelpers_workForWindowsAndPosix() {
        assertEquals("C:\\Users\\User\\file.txt", joinRemotePath("C:\\Users\\User", "file.txt"))
        assertEquals("C:\\Users\\User\\file.txt", joinRemotePath("C:\\Users\\User\\", "file.txt"))
        assertEquals("C:\\file.txt", joinRemotePath("C:\\", "file.txt"))
        assertEquals("/home/user/file.txt", joinRemotePath("/home/user", "file.txt"))
        assertEquals("file.txt", joinRemotePath("", "file.txt"))
        assertEquals("folder/sub", normalizeBasePath("/folder/sub/"))
        assertEquals("folder/sub", normalizeBasePath("\\folder\\sub\\"))
    }

    @Test
    fun sortFileItems_keepsFoldersFirstAndSortsFiles() {
        val folderB = TestItem("b", true, 0, 10, FileKind.FOLDER)
        val folderA = TestItem("A", true, 0, 20, FileKind.FOLDER)
        val small = TestItem("small.txt", false, 10, 100, FileKind.TEXT)
        val big = TestItem("big.bin", false, 1000, 50, FileKind.OTHER)
        val items = listOf(small, folderB, big, folderA)

        assertEquals(
            listOf("A", "b", "big.bin", "small.txt"),
            sortFileItems(items, SortKey.NAME, ascending = true).map { it.name },
        )
        assertEquals(
            listOf("A", "b", "small.txt", "big.bin"),
            sortFileItems(items, SortKey.SIZE, ascending = true).map { it.name },
        )
        assertEquals(
            listOf("b", "A", "big.bin", "small.txt"),
            sortFileItems(items, SortKey.SIZE, ascending = false).map { it.name },
        )
        assertEquals(
            listOf("A", "b", "big.bin", "small.txt"),
            sortFileItems(items, SortKey.DATE, ascending = true).map { it.name },
        )
        assertEquals(
            listOf("A", "b", "small.txt", "big.bin"),
            sortFileItems(items, SortKey.TYPE, ascending = true).map { it.name },
        )
    }
}
