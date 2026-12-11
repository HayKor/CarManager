package ru.haykor.carmanager.core.data.repository

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import io.github.vinceglb.filekit.*
import io.github.vinceglb.filekit.exceptions.FileKitException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.haykor.carmanager.core.data.local.di.FilesDir
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult
import java.io.File
import java.io.IOException
import kotlin.time.Clock
import kotlin.uuid.Uuid

@ContributesBinding(AppScope::class)
@Inject
class DefaultAttachmentRepository(@FilesDir private val filesDir: PlatformFile, private val clock: Clock) :
    AttachmentRepository {

    private val attachmentsDir = filesDir / ATTACHMENTS_DIR

    override suspend fun importFile(source: String, kind: AttachmentKind): DataResult<Attachment, DataError> =
        withContext(Dispatchers.IO) {
            try {
                val input = PlatformFile(source)
                val rawExt = input.extension.lowercase().ifBlank {
                    if (kind == AttachmentKind.PDF) "pdf" else "jpg"
                }
                val fileName = "${Uuid.random()}.$rawExt"
                val relativePath = "$ATTACHMENTS_DIR/$fileName"
                val destination = filesDir.resolve(relativePath)

                attachmentsDir.createDirectories()
                destination write input

                val sizeBytes = File(filesDir.path, relativePath).length()
                val displayName = input.name.ifBlank {
                    source.substringAfterLast('/').ifBlank { fileName }
                }

                DataResult.Success(
                    Attachment(
                        id = AttachmentId.random(),
                        kind = kind,
                        mimeType = mimeTypeFor(kind, rawExt),
                        displayName = displayName,
                        sizeBytes = sizeBytes,
                        relativePath = relativePath,
                        sortOrder = 0,
                        createdAt = clock.now().toEpochMilliseconds()
                    )
                )
            } catch (_: IOException) {
                DataResult.Failure(DataError.Local.Unknown)
            } catch (_: FileKitException) {
                DataResult.Failure(DataError.Local.Unknown)
            }
        }

    override suspend fun deleteFiles(relativePaths: List<String>): EmptyResult<DataError> =
        withContext(Dispatchers.IO) {
            relativePaths.forEach { key ->
                File(filesDir.path, key).delete()
            }
            DataResult.Success(Unit)
        }

    override suspend fun saveImageToGallery(relativePath: String): EmptyResult<DataError> {
        val image = filesDir.resolve(relativePath)
        val result = FileKit.saveImageToGallery(image)
        return if (result.isSuccess) {
            DataResult.Success(Unit)
        } else {
            DataResult.Failure(DataError.Local.Unknown)
        }
    }

    private fun mimeTypeFor(kind: AttachmentKind, extension: String): String = when (kind) {
        AttachmentKind.PDF -> "application/pdf"

        AttachmentKind.IMAGE -> when (extension) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic", "heif" -> "image/heic"
            else -> "image/jpeg"
        }
    }

    private companion object {
        const val ATTACHMENTS_DIR = "attachments"
    }
}
