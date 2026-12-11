package ru.haykor.carmanager.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.designsystem.CmDropdownField
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.model.ServiceCategory
import ru.haykor.carmanager.service_editor_category

/** Dropdown picker for selecting a [ServiceCategory]. */
@Composable
fun CategoryPicker(
    selectedName: String,
    categories: List<ServiceCategory>,
    enabled: Boolean,
    onSelect: (ServiceCategoryId) -> Unit,
    modifier: Modifier = Modifier
) {
    CmDropdownField(
        selectedText = selectedName,
        options = categories,
        label = stringResource(Res.string.service_editor_category),
        onSelect = { onSelect(it.id) },
        optionLabel = { it.name },
        enabled = enabled,
        modifier = modifier
    )
}
