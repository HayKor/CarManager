package ru.haykor.carmanager.feature.reminders.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.car_reminders_mode_custom
import ru.haykor.carmanager.car_reminders_mode_default
import ru.haykor.carmanager.car_reminders_mode_off
import ru.haykor.carmanager.chevron_left
import ru.haykor.carmanager.core.designsystem.CmNavRow
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.CmSegmentedGap
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.designsystem.cmSegmentedShape
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.feature.reminders.component.CarRemindersComponent
import ru.haykor.carmanager.feature.reminders.component.CarRemindersEvent
import ru.haykor.carmanager.feature.reminders.component.CarRemindersIntent
import ru.haykor.carmanager.feature.reminders.component.CarRemindersState
import ru.haykor.carmanager.feature.reminders.component.CarRuleEditorState
import ru.haykor.carmanager.feature.reminders.component.CarRuleRow
import ru.haykor.carmanager.feature.reminders.component.RuleMode
import ru.haykor.carmanager.go_back
import ru.haykor.carmanager.settings_section_reminders

@Composable
fun CarRemindersScreen(component: CarRemindersComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val context = LocalContext.current
    val notificationsEnabled = rememberNotificationsEnabledState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        notificationsEnabled.value = areNotificationsEnabled(context)
        component.accept(CarRemindersIntent.NotificationPermissionResult)
    }

    ObserveAsEvents(component.events) { event ->
        when (event) {
            is CarRemindersEvent.SaveFailed -> {
                Toast.makeText(context, getString(event.error.toMessageRes()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    CarRemindersContent(
        state = state,
        onIntent = component::accept,
        onSave = {
            if (state.editor?.mode == RuleMode.CUSTOM &&
                shouldRequestNotificationPermission(context, notificationsEnabled.value)
            ) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            component.accept(CarRemindersIntent.SaveClicked)
        },
        modifier = modifier
    )
}

@Composable
internal fun CarRemindersContent(
    state: CarRemindersState,
    onIntent: (CarRemindersIntent) -> Unit,
    onSave: () -> Unit,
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
                    IconButton(onClick = { onIntent(CarRemindersIntent.BackClicked) }) {
                        Icon(
                            painter = painterResource(Res.drawable.chevron_left),
                            contentDescription = stringResource(Res.string.go_back)
                        )
                    }
                },
                title = {
                    Text(
                        text = state.carTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        },
        modifier = modifier.fillMaxSize()
    ) { padding ->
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
            item(key = "reminders_header") {
                CmSectionHeader(stringResource(Res.string.settings_section_reminders))
            }

            itemsIndexed(state.rows, key = { _, row -> row.category.id.value }) { index, row ->
                CarRuleRowItem(
                    row = row,
                    distanceUnit = state.distanceUnit,
                    shapes = cmSegmentedShape(index, state.rows.size),
                    enabled = !state.isSaving,
                    onClick = { onIntent(CarRemindersIntent.RowClicked(row.category.id)) }
                )
            }
        }
    }

    state.editor?.let { editor ->
        CarRuleEditor(
            editor = editor,
            distanceUnit = state.distanceUnit,
            isSaving = state.isSaving,
            onIntent = onIntent,
            onSave = onSave
        )
    }
}

@Composable
private fun CarRuleRowItem(
    row: CarRuleRow,
    distanceUnit: DistanceUnit,
    shapes: ListItemShapes,
    enabled: Boolean,
    onClick: () -> Unit
) {
    CmNavRow(
        onClick = onClick,
        shapes = shapes,
        enabled = enabled,
        supportingContent = if (row.mode == RuleMode.OFF) {
            null
        } else {
            { Text(intervalSummary(row.effectiveRule, distanceUnit)) }
        },
        trailingContent = {
            Text(
                text = row.mode.label(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
        Text(row.category.name)
    }
}

@Composable
private fun CarRuleEditor(
    editor: CarRuleEditorState,
    distanceUnit: DistanceUnit,
    isSaving: Boolean,
    onIntent: (CarRemindersIntent) -> Unit,
    onSave: () -> Unit
) {
    ReminderRuleDialog(
        title = editor.categoryName,
        intervalKm = editor.intervalKm,
        intervalMonths = editor.intervalMonths,
        distanceUnit = distanceUnit,
        error = editor.error?.let { stringResource(it.toMessageRes()) },
        isSaving = isSaving,
        onIntervalKmChange = { onIntent(CarRemindersIntent.IntervalKmChanged(it)) },
        onIntervalMonthsChange = { onIntent(CarRemindersIntent.IntervalMonthsChanged(it)) },
        onSave = onSave,
        onDismiss = { onIntent(CarRemindersIntent.EditorDismissed) },
        fieldsEnabled = editor.mode == RuleMode.CUSTOM,
        header = {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                RuleMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = editor.mode == mode,
                        onClick = { onIntent(CarRemindersIntent.ModeChanged(mode)) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = RuleMode.entries.size),
                        enabled = !isSaving
                    ) {
                        Text(mode.label())
                    }
                }
            }
        }
    )
}

@Composable
private fun RuleMode.label(): String = stringResource(
    when (this) {
        RuleMode.DEFAULT -> Res.string.car_reminders_mode_default
        RuleMode.CUSTOM -> Res.string.car_reminders_mode_custom
        RuleMode.OFF -> Res.string.car_reminders_mode_off
    }
)
