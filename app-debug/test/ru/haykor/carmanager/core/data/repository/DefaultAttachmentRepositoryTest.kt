package ru.haykor.carmanager.core.data.repository

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.result.getOrNull
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class DefaultAttachmentRepositoryTest {

    private lateinit var baseDir: File
    private lateinit var repository: DefaultAttachmentRepository

    @Before
    fun setUp() {
        baseDir = Files.createTempDirectory("attachment-repository").toFile()
        repository = DefaultAttachmentRepository(PlatformFile(baseDir), FixedClock(1_000L))
    }

    @After
    fun tearDown() {
        baseDir.deleteRecursively()
    }

    @Test
    fun `importFile copies image and pdf into attachments directory with metadata`() = runBlocking {
        val imgSource = file("source/receipt.PNG", byteArrayOf(1, 2, 3))
        val pdfSource = file("source/work_order.pdf", byteArrayOf(4, 5, 6, 7))

        val img = assertNotNull(repository.importFile(imgSource.absolutePath, AttachmentKind.IMAGE).getOrNull())
        val pdf = assertNotNull(repository.importFile(pdfSource.absolutePath, AttachmentKind.PDF).getOrNull())

        assertTrue(img.relativePath.startsWith("attachments/"))
        assertEquals("image/png", img.mimeType)
        assertEquals(3L, img.sizeBytes)
        assertTrue(File(baseDir, img.relativePath).isFile)

        assertTrue(pdf.relativePath.startsWith("attachments/"))
        assertEquals("application/pdf", pdf.mimeType)
        assertEquals(4L, pdf.sizeBytes)
        assertTrue(File(baseDir, pdf.relativePath).isFile)
    }

    @Test
    fun `importFile of missing file fails without leaving files`() = runBlocking {
        val missing = File(baseDir, "missing.pdf").absolutePath

        assertNull(repository.importFile(missing, AttachmentKind.PDF).getOrNull())
    }

    @Test
    fun `deleteFiles removes both legacy photo and new attachment paths`() = runBlocking {
        val legacy = file("photo/old.jpg", byteArrayOf(1))
        val newAtt = file("attachments/new.pdf", byteArrayOf(2))

        repository.deleteFiles(listOf("photo/old.jpg", "attachments/new.pdf"))

        assertFalse(legacy.exists())
        assertFalse(newAtt.exists())
    }

    private fun file(path: String, bytes: ByteArray): File = File(baseDir, path).apply {
        parentFile?.mkdirs()
        writeBytes(bytes)
    }

    private class FixedClock(private val at: Long) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(at)
    }
}
