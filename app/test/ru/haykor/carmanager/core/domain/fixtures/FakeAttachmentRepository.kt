package ru.haykor.carmanager.core.domain.fixtures

import kotlinx.coroutines.CompletableDeferred
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.domain.repository.AttachmentRepository
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

internal class FakeAttachmentRepository : AttachmentRepository {

    val imported = mutableListOf<Pair<String, AttachmentKind>>()
    val deletedFiles = mutableListOf<List<String>>()
    val savedToGallery = mutableListOf<String>()

    var importResult: DataResult<Attachment, DataError>? = null
    var deleteResult: EmptyResult<DataError>? = null
    var saveToGalleryResult: EmptyResult<DataError>? = null
    var importGate: CompletableDeferred<Unit>? = null
    private val importGates = mutableMapOf<String, CompletableDeferred<Unit>>()

    fun gateImport(source: String): CompletableDeferred<Unit> =
        CompletableDeferred<Unit>().also { importGates[source] = it }

    override suspend fun importFile(source: String, kind: AttachmentKind): DataResult<Attachment, DataError> {
        val index = imported.size + 1
        imported.add(source to kind)
        importGates[source]?.await()
        importGate?.await()
        return importResult ?: DataResult.Success(
            Attachment(
                id = AttachmentId.random(),
                kind = kind,
                mimeType = if (kind == AttachmentKind.PDF) "application/pdf" else "image/jpeg",
                displayName = source.substringAfterLast('/'),
                sizeBytes = 512L,
                relativePath = if (kind == AttachmentKind.PDF) {
                    "attachments/doc_$index.pdf"
                } else {
                    "attachments/img_$index.jpg"
                },
                sortOrder = index - 1,
                createdAt = index.toLong()
            )
        )
    }

    override suspend fun deleteFiles(relativePaths: List<String>): EmptyResult<DataError> {
        deletedFiles.add(relativePaths)
        return deleteResult ?: DataResult.Success(Unit)
    }

    override suspend fun saveImageToGallery(relativePath: String): EmptyResult<DataError> {
        savedToGallery.add(relativePath)
        return saveToGalleryResult ?: DataResult.Success(Unit)
    }
}
