package ru.haykor.carmanager.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.designsystem.CmSegmentedColumn
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.domain.AttachmentId
import ru.haykor.carmanager.core.domain.model.Attachment
import ru.haykor.carmanager.core.domain.model.AttachmentKind
import ru.haykor.carmanager.core.ui.theme.AppTheme
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentStrip(
    attachments: List<Attachment>,
    isImporting: Boolean,
    enabled: Boolean,
    canAddMore: Boolean,
    allowedKinds: Set<AttachmentKind>,
    onAttachmentClick: (Attachment) -> Unit,
    onRemoveClick: (AttachmentId) -> Unit,
    onAddImageClick: () -> Unit,
    onAddPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current
    var showPickerSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.xs)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            attachments.forEach { attachment ->
                key(attachment.id.value) {
                    AttachmentTile(
                        attachment = attachment,
                        enabled = enabled,
                        onClick = { onAttachmentClick(attachment) },
                        onRemoveClick = { onRemoveClick(attachment.id) }
                    )
                }
            }

            if (canAddMore && allowedKinds.isNotEmpty()) {
                AddAttachmentTile(
                    isImporting = isImporting,
                    enabled = enabled && !isImporting,
                    onClick = {
                        when {
                            AttachmentKind.IMAGE in allowedKinds && AttachmentKind.PDF in allowedKinds -> {
                                showPickerSheet = true
                            }

                            AttachmentKind.IMAGE in allowedKinds -> onAddImageClick()

                            AttachmentKind.PDF in allowedKinds -> onAddPdfClick()
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = !canAddMore,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Text(
                text = stringResource(Res.string.attachments_limit_reached),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (showPickerSheet) {
        ModalBottomSheet(onDismissRequest = { showPickerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md)
                    .padding(bottom = spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                Text(
                    text = stringResource(Res.string.attachments_add),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = spacing.xs)
                )
                val rows = buildList<@Composable (androidx.compose.material3.ListItemShapes) -> Unit> {
                    if (AttachmentKind.IMAGE in allowedKinds) {
                        add { shapes ->
                            CmNavRow(
                                onClick = {
                                    showPickerSheet = false
                                    onAddImageClick()
                                },
                                shapes = shapes,
                                leadingContent = {
                                    Icon(
                                        painter = painterResource(Res.drawable.image),
                                        contentDescription = null
                                    )
                                }
                            ) {
                                Text(stringResource(Res.string.attachments_add_photo))
                            }
                        }
                    }
                    if (AttachmentKind.PDF in allowedKinds) {
                        add { shapes ->
                            CmNavRow(
                                onClick = {
                                    showPickerSheet = false
                                    onAddPdfClick()
                                },
                                shapes = shapes,
                                leadingContent = {
                                    Icon(
                                        painter = painterResource(Res.drawable.description),
                                        contentDescription = null
                                    )
                                }
                            ) {
                                Text(stringResource(Res.string.attachments_add_pdf))
                            }
                        }
                    }
                }
                CmSegmentedColumn(items = rows) { render, shapes -> render(shapes) }
            }
        }
    }
}

@Composable
private fun AttachmentTile(attachment: Attachment, enabled: Boolean, onClick: () -> Unit, onRemoveClick: () -> Unit) {
    val spacing = LocalSpacing.current
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val sts = LocalSharedTransitionScope.current
    val imageSharedState = if (attachment.kind == AttachmentKind.IMAGE && sts != null) {
        with(sts) { rememberSharedContentState(attachment.relativePath) }
    } else {
        null
    }
    val tileSize = 80.dp
    val badgeSize = 28.dp
    val overhang = badgeSize / 2
    val removeLabel = stringResource(Res.string.attachments_remove)

    Box(Modifier.size(tileSize + overhang)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = overhang, end = overhang)
                .fillMaxSize()
                .clip(ListItemDefaults.shapes().shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(enabled = enabled, onClick = onClick)
        ) {
            when (attachment.kind) {
                AttachmentKind.IMAGE -> {
                    if (isPreview) {
                        Icon(
                            painter = painterResource(Res.drawable.image),
                            contentDescription = attachment.displayName,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val file = remember(attachment.relativePath) {
                            File(context.filesDir, attachment.relativePath)
                        }
                        AsyncImage(
                            model = file,
                            contentDescription = attachment.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .then(
                                    if (imageSharedState != null) {
                                        Modifier.sharedElement(imageSharedState)
                                    } else {
                                        Modifier
                                    }
                                )
                                .matchParentSize()
                        )
                    }
                }

                AttachmentKind.PDF -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(spacing.xs),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.description),
                            contentDescription = attachment.displayName,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(spacing.xxs))
                        Text(
                            text = attachment.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(Res.string.attachments_pdf_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (enabled) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .then(
                        if (imageSharedState != null) {
                            Modifier
                                .aboveSharedElements(CmZIndex.SHARED) {
                                    isTransitionActive && imageSharedState.isMatchFound
                                }
                                .transitionAnimation()
                        } else {
                            Modifier
                        }
                    )
                    .size(badgeSize)
                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = removeLabel,
                        onClick = onRemoveClick
                    )
            ) {
                Icon(
                    painter = painterResource(Res.drawable.close),
                    contentDescription = removeLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AddAttachmentTile(isImporting: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val tileSize = 80.dp
    val badgeSize = 28.dp
    val overhang = badgeSize / 2
    val addLabel = stringResource(Res.string.attachments_add)

    Box(Modifier.size(tileSize + overhang)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = overhang, end = overhang)
                .fillMaxSize()
                .clip(ListItemDefaults.shapes().shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(enabled = enabled, onClick = onClick)
        ) {
            if (isImporting) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    painter = painterResource(Res.drawable.plus),
                    contentDescription = addLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AttachmentStripPreview() = AppTheme {
    Surface(modifier = Modifier.padding(16.dp)) {
        AttachmentStrip(
            attachments = listOf(
                Attachment(
                    id = AttachmentId("1"),
                    kind = AttachmentKind.IMAGE,
                    mimeType = "image/jpeg",
                    displayName = "receipt.jpg",
                    sizeBytes = 1024L,
                    relativePath = "attachments/1.jpg",
                    sortOrder = 0,
                    createdAt = 0L
                ),
                Attachment(
                    id = AttachmentId("2"),
                    kind = AttachmentKind.PDF,
                    mimeType = "application/pdf",
                    displayName = "work_order_60k.pdf",
                    sizeBytes = 4096L,
                    relativePath = "attachments/2.pdf",
                    sortOrder = 1,
                    createdAt = 1L
                )
            ),
            isImporting = false,
            enabled = true,
            canAddMore = true,
            allowedKinds = setOf(AttachmentKind.IMAGE, AttachmentKind.PDF),
            onAttachmentClick = {},
            onRemoveClick = {},
            onAddImageClick = {},
            onAddPdfClick = {}
        )
    }
}
