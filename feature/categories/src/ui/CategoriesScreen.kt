package ru.haykor.carmanager.feature.categories.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.cancel
import ru.haykor.carmanager.categories_action_change
import ru.haykor.carmanager.categories_add
import ru.haykor.carmanager.categories_add_dialog_title
import ru.haykor.carmanager.categories_delete_blocked_in_use
import ru.haykor.carmanager.categories_delete_blocked_last
import ru.haykor.carmanager.categories_delete_blocked_title
import ru.haykor.carmanager.categories_delete_text
import ru.haykor.carmanager.categories_delete_title
import ru.haykor.carmanager.categories_field_name
import ru.haykor.carmanager.categories_more_options
import ru.haykor.carmanager.categories_rename_dialog_title
import ru.haykor.carmanager.categories_title
import ru.haykor.carmanager.chevron_left
import ru.haykor.carmanager.core.designsystem.CmSegmentedGap
import ru.haykor.carmanager.core.designsystem.FormTextField
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.CategoryError
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.theme.AppTheme
import ru.haykor.carmanager.core.ui.toUiText
import ru.haykor.carmanager.delete
import ru.haykor.carmanager.edit
import ru.haykor.carmanager.error_category_duplicate
import ru.haykor.carmanager.error_required
import ru.haykor.carmanager.error_too_long
import ru.haykor.carmanager.error_unknown
import ru.haykor.carmanager.feature.categories.component.CategoriesComponent
import ru.haykor.carmanager.feature.categories.component.CategoriesEvent
import ru.haykor.carmanager.feature.categories.component.CategoriesIntent
import ru.haykor.carmanager.feature.categories.component.CategoriesState
import ru.haykor.carmanager.feature.categories.component.CategoryDialog
import ru.haykor.carmanager.feature.categories.component.DeleteBlockedReason
import ru.haykor.carmanager.go_back
import ru.haykor.carmanager.more_vert
import ru.haykor.carmanager.ok
import ru.haykor.carmanager.plus
import ru.haykor.carmanager.save

@Composable
fun CategoriesScreen(component: CategoriesComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val context = LocalContext.current

    ObserveAsEvents(component.events) { event ->
        when (event) {
            is CategoriesEvent.Failed -> {
                Toast.makeText(context, getString(event.error.toUiText()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    CategoriesContent(
        state = state,
        onIntent = component::accept,
        modifier = modifier
    )
}

@Composable
internal fun CategoriesContent(
    state: CategoriesState,
    onIntent: (CategoriesIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalSpacing.current

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = { onIntent(CategoriesIntent.BackClicked) }) {
                        Icon(
                            painter = painterResource(Res.drawable.chevron_left),
                            contentDescription = stringResource(Res.string.go_back)
                        )
                    }
                },
                title = { Text(stringResource(Res.string.categories_title)) }
            )
        },
        modifier = modifier.fillMaxSize()
    ) { padding ->
        if (state.isLoading) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                CircularProgressIndicator()
            }
        } else {
            val totalRows = state.categories.size + 1
            LazyColumn(
                contentPadding = PaddingValues(
                    start = spacing.md,
                    end = spacing.md,
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + spacing.md
                ),
                verticalArrangement = Arrangement.spacedBy(CmSegmentedGap),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(state.categories, key = { _, category -> category.id.value }) { index, category ->
                    CategoryRow(
                        category = category,
                        shapes = cmSegmentedShape(index = index, count = totalRows),
                        enabled = !state.isCheckingDelete && state.dialog == null,
                        onChangeClick = { onIntent(CategoriesIntent.ChangeClicked(category)) },
                        onDeleteClick = { onIntent(CategoriesIntent.DeleteClicked(category)) }
                    )
                }

                item(key = "add_category") {
                    AddCategoryRow(
                        shapes = cmSegmentedShape(index = state.categories.size, count = totalRows),
                        enabled = !state.isCheckingDelete && state.dialog == null,
                        onClick = { onIntent(CategoriesIntent.AddClicked) }
                    )
                }
            }
        }
    }

    state.dialog?.let { dialog ->
        when (dialog) {
            is CategoryDialog.Editor -> CategoryEditorDialog(
                dialog = dialog,
                onNameChange = { onIntent(CategoriesIntent.NameChanged(it)) },
                onSave = { onIntent(CategoriesIntent.SaveClicked) },
                onDismiss = { onIntent(CategoriesIntent.DialogDismissed) }
            )

            is CategoryDialog.ConfirmDelete -> ConfirmDeleteCategoryDialog(
                dialog = dialog,
                onConfirm = { onIntent(CategoriesIntent.DeleteConfirmed) },
                onDismiss = { onIntent(CategoriesIntent.DialogDismissed) }
            )

            is CategoryDialog.DeleteBlocked -> DeleteBlockedDialog(
                dialog = dialog,
                onDismiss = { onIntent(CategoriesIntent.DialogDismissed) }
            )
        }
    }
}

@Composable
private fun CategoryRow(
    category: ServiceCategory,
    shapes: ListItemShapes,
    enabled: Boolean,
    onChangeClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var expanded by remember(category.id) { mutableStateOf(false) }

    SegmentedListItem(
        onClick = { expanded = true },
        shapes = shapes,
        enabled = enabled,
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = {
            Box {
                IconButton(
                    onClick = { expanded = true },
                    enabled = enabled
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.more_vert),
                        contentDescription = stringResource(Res.string.categories_more_options, category.name)
                    )
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    DropdownMenuItem(
                        onClick = {
                            expanded = false
                            onChangeClick()
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.edit),
                                contentDescription = null
                            )
                        },
                        text = { Text(stringResource(Res.string.categories_action_change)) }
                    )
                    DropdownMenuItem(
                        onClick = {
                            expanded = false
                            onDeleteClick()
                        },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(Res.drawable.delete),
                                tint = MaterialTheme.colorScheme.error,
                                contentDescription = null
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(Res.string.delete),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    )
                }
            }
        },
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(category.name)
    }
}

@Composable
private fun AddCategoryRow(shapes: ListItemShapes, enabled: Boolean, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        enabled = enabled,
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            Icon(
                painter = painterResource(Res.drawable.plus),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(Res.string.categories_add),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun CategoryEditorDialog(
    dialog: CategoryDialog.Editor,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleRes = if (dialog.isEditing) {
        Res.string.categories_rename_dialog_title
    } else {
        Res.string.categories_add_dialog_title
    }

    AlertDialog(
        onDismissRequest = { if (!dialog.isSaving) onDismiss() },
        title = { Text(stringResource(titleRes)) },
        text = {
            FormTextField(
                value = dialog.name,
                onValueChange = onNameChange,
                onFocusLost = {},
                label = stringResource(Res.string.categories_field_name),
                error = dialog.error?.toUiMessage(),
                enabled = !dialog.isSaving,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onSave() }),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !dialog.isSaving) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !dialog.isSaving) {
                Text(stringResource(Res.string.cancel))
            }
        }
    )
}

@Composable
private fun ConfirmDeleteCategoryDialog(
    dialog: CategoryDialog.ConfirmDelete,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!dialog.isDeleting) onDismiss() },
        title = { Text(stringResource(Res.string.categories_delete_title)) },
        text = { Text(stringResource(Res.string.categories_delete_text, dialog.category.name)) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !dialog.isDeleting) {
                Text(
                    text = stringResource(Res.string.delete),
                    color = MaterialTheme.colorScheme.error
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !dialog.isDeleting) {
                Text(stringResource(Res.string.cancel))
            }
        }
    )
}

@Composable
private fun DeleteBlockedDialog(dialog: CategoryDialog.DeleteBlocked, onDismiss: () -> Unit) {
    val message = when (dialog.reason) {
        DeleteBlockedReason.IN_USE -> stringResource(
            Res.string.categories_delete_blocked_in_use,
            dialog.categoryName
        )

        DeleteBlockedReason.LAST_CATEGORY -> stringResource(Res.string.categories_delete_blocked_last)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.categories_delete_blocked_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.ok))
            }
        }
    )
}

@Composable
private fun CategoryError.toUiMessage(): String? = when (this) {
    CategoryError.NameRequired -> stringResource(Res.string.error_required)

    is CategoryError.NameTooLong -> stringResource(Res.string.error_too_long, maxLength)

    CategoryError.DuplicateName -> stringResource(Res.string.error_category_duplicate)

    CategoryError.InUse,
    CategoryError.LastCategory -> null

    is CategoryError.Data -> stringResource(Res.string.error_unknown)
}

@Preview(showBackground = true)
@Composable
private fun CategoriesContentPreview() {
    AppTheme {
        CategoriesContent(
            state = CategoriesState(
                isLoading = false,
                categories = listOf(
                    ServiceCategory(ServiceCategoryId("1"), "Oil Change"),
                    ServiceCategory(ServiceCategoryId("2"), "Brake Service"),
                    ServiceCategory(ServiceCategoryId("3"), "Tire Replacement")
                )
            ),
            onIntent = {}
        )
    }
}
