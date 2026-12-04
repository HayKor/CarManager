package ru.haykor.carmanager.feature.reminders.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.Res
import ru.haykor.carmanager.core.designsystem.CmSectionHeader
import ru.haykor.carmanager.core.designsystem.LocalSpacing
import ru.haykor.carmanager.core.domain.ServiceCategoryId
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.formatNumber
import ru.haykor.carmanager.error_reminder_interval_invalid
import ru.haykor.carmanager.error_reminder_interval_required
import ru.haykor.carmanager.error_unknown
import ru.haykor.carmanager.feature.reminders.REMINDER_CHANNEL_ID
import ru.haykor.carmanager.feature.reminders.component.CategoryRuleRow
import ru.haykor.carmanager.feature.reminders.component.ReminderRuleEditorState
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsComponent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsEvent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsIntent
import ru.haykor.carmanager.feature.reminders.component.RemindersSettingsState
import ru.haykor.carmanager.settings_interval_km
import ru.haykor.carmanager.settings_interval_months
import ru.haykor.carmanager.settings_interval_not_set
import ru.haykor.carmanager.settings_interval_separator
import ru.haykor.carmanager.settings_notifications_off
import ru.haykor.carmanager.settings_notifications_off_description
import ru.haykor.carmanager.settings_open_notification_settings
import ru.haykor.carmanager.settings_section_reminders
import ru.haykor.carmanager.title_settings

@Composable
fun RemindersSettingsScreen(component: RemindersSettingsComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val context = LocalContext.current
    val notificationsEnabled = rememberNotificationsEnabledState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        notificationsEnabled.value = areNotificationsEnabled(context)
        component.accept(RemindersSettingsIntent.NotificationPermissionResult)
    }

    ObserveAsEvents(component.events) { event ->
        when (event) {
            is RemindersSettingsEvent.SaveFailed -> {
                Toast.makeText(context, getString(event.error.toMessageRes()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    RemindersSettingsContent(
        state = state,
        notificationsEnabled = notificationsEnabled.value,
        onIntent = component::accept,
        onToggle = { categoryId, enabled ->
            if (enabled && shouldRequestNotificationPermission(context, notificationsEnabled.value)) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            component.accept(RemindersSettingsIntent.Toggled(categoryId, enabled))
        },
        onOpenNotificationSettings = { context.startActivity(notificationSettingsIntent(context)) },
        modifier = modifier
    )
}

@Composable
internal fun RemindersSettingsContent(
    state: RemindersSettingsState,
    notificationsEnabled: Boolean,
    onIntent: (RemindersSettingsIntent) -> Unit,
    onToggle: (ServiceCategoryId, Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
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
                title = { Text(stringResource(Res.string.title_settings)) }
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
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
            modifier = Modifier.fillMaxSize()
        ) {
            if (!notificationsEnabled) {
                item(key = "notifications_off") {
                    NotificationsOffBanner(onOpenSettings = onOpenNotificationSettings)
                }
            }

            item(key = "reminders_header") {
                CmSectionHeader(stringResource(Res.string.settings_section_reminders))
            }

            items(state.rows, key = { it.category.id.value }) { row ->
                ReminderRuleRow(
                    row = row,
                    enabled = !state.isSaving,
                    onEdit = { onIntent(RemindersSettingsIntent.EditClicked(row.category.id)) },
                    onToggle = { enabled -> onToggle(row.category.id, enabled) }
                )
            }
        }
    }

    state.editor?.let { editor ->
        ReminderRuleEditor(
            editor = editor,
            isSaving = state.isSaving,
            onIntent = onIntent
        )
    }
}

@Composable
private fun ReminderRuleRow(row: CategoryRuleRow, enabled: Boolean, onEdit: () -> Unit, onToggle: (Boolean) -> Unit) {
    val spacing = LocalSpacing.current

    ListItem(
        supportingContent = { Text(intervalSummary(row.rule)) },
        trailingContent = {
            Switch(
                checked = row.rule?.enabled == true,
                onCheckedChange = onToggle,
                enabled = enabled,
                modifier = Modifier.padding(start = spacing.xs)
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onEdit)
    ) {
        Text(row.category.name)
    }
}

@Composable
internal fun intervalSummary(rule: ReminderRule?): String {
    val km = rule?.intervalKm
    val months = rule?.intervalMonths
    return when {
        km != null && months != null -> listOf(
            stringResource(Res.string.settings_interval_km, formatNumber(km)),
            stringResource(Res.string.settings_interval_months, months)
        ).joinToString(stringResource(Res.string.settings_interval_separator))

        km != null -> stringResource(Res.string.settings_interval_km, formatNumber(km))

        months != null -> stringResource(Res.string.settings_interval_months, months)

        else -> stringResource(Res.string.settings_interval_not_set)
    }
}

@Composable
private fun NotificationsOffBanner(onOpenSettings: () -> Unit) {
    ListItem(
        supportingContent = { Text(stringResource(Res.string.settings_notifications_off_description)) },
        trailingContent = {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(Res.string.settings_open_notification_settings))
            }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Text(stringResource(Res.string.settings_notifications_off))
    }
}

@Composable
private fun ReminderRuleEditor(
    editor: ReminderRuleEditorState,
    isSaving: Boolean,
    onIntent: (RemindersSettingsIntent) -> Unit
) {
    ReminderRuleDialog(
        title = editor.categoryName,
        intervalKm = editor.intervalKm,
        intervalMonths = editor.intervalMonths,
        error = editor.error?.let { stringResource(it.toMessageRes()) },
        isSaving = isSaving,
        onIntervalKmChange = { onIntent(RemindersSettingsIntent.IntervalKmChanged(it)) },
        onIntervalMonthsChange = { onIntent(RemindersSettingsIntent.IntervalMonthsChanged(it)) },
        onSave = { onIntent(RemindersSettingsIntent.SaveClicked) },
        onDismiss = { onIntent(RemindersSettingsIntent.EditorDismissed) }
    )
}

internal fun ReminderRuleError.toMessageRes(): StringResource = when (this) {
    ReminderRuleError.AtLeastOneIntervalRequired -> Res.string.error_reminder_interval_required
    ReminderRuleError.InvalidInterval -> Res.string.error_reminder_interval_invalid
    is ReminderRuleError.Data -> Res.string.error_unknown
}

/**
 * Tracks whether reminders can reach the user. Recomputed on every resume so returning from the
 * system notification settings updates the banner; the observer is removed when the screen leaves composition.
 */
@Composable
internal fun rememberNotificationsEnabledState(): MutableState<Boolean> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val notificationsEnabled = remember(context) { mutableStateOf(areNotificationsEnabled(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled.value = areNotificationsEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return notificationsEnabled
}

/** Mirrors ReminderNotifier: platform toggle plus a blocked or missing reminder channel both count as enabled. */
internal fun areNotificationsEnabled(context: Context): Boolean {
    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return false
    val channel = manager.getNotificationChannel(REMINDER_CHANNEL_ID)
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}

internal fun shouldRequestNotificationPermission(context: Context, notificationsEnabled: Boolean): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !notificationsEnabled &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

private fun notificationSettingsIntent(context: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
