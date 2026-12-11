package ru.haykor.carmanager.core.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.path
import ru.haykor.carmanager.core.domain.model.AttachmentKind

/** Launchers for picking image and PDF attachments from system storage. */
class AttachmentPickers(val launchImage: () -> Unit, val launchPdf: () -> Unit)

/** Remembers image and PDF file picker launchers and reports picked paths to [onPicked]. */
@Composable
fun rememberAttachmentPickers(onPicked: (sourcePath: String?, kind: AttachmentKind) -> Unit): AttachmentPickers {
    val imageLauncher = rememberFilePickerLauncher(
        type = FileKitType.Image,
        onError = { failure -> Log.d("AttachmentPickers", "Image picker failed: ${failure.message}") }
    ) { image ->
        onPicked(image?.path, AttachmentKind.IMAGE)
    }

    val pdfLauncher = rememberFilePickerLauncher(
        type = FileKitType.File(extensions = listOf("pdf")),
        onError = { failure -> Log.d("AttachmentPickers", "PDF picker failed: ${failure.message}") }
    ) { pdf ->
        onPicked(pdf?.path, AttachmentKind.PDF)
    }

    return remember(imageLauncher, pdfLauncher) {
        AttachmentPickers(
            launchImage = { imageLauncher.launch() },
            launchPdf = { pdfLauncher.launch() }
        )
    }
}
