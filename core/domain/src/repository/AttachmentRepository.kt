package ru.haykor.carmanager.core.domain.repository

import ru.haykor.carmanager.core.domain.error.DataError
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.result.DataResult
import ru.haykor.carmanager.core.result.EmptyResult

interface AttachmentRepository {
    suspend fun importFile(source: String, kind: AttachmentKind): DataResult<Attachment, DataError>
    suspend fun deleteFiles(relativePaths: List<String>): EmptyResult<DataError>
    suspend fun saveImageToGallery(relativePath: String): EmptyResult<DataError>
}
