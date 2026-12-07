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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import ru.haykor.carmanager.*
import ru.haykor.carmanager.core.designsystem.*
import ru.haykor.carmanager.core.domain.error.ReminderRuleError
import ru.haykor.carmanager.core.domain.model.DistanceUnit
import ru.haykor.carmanager.core.domain.model.ReminderRule
import ru.haykor.carmanager.core.presentation.coroutines.ObserveAsEvents
import ru.haykor.carmanager.core.ui.formatNumber
import ru.haykor.carmanager.core.ui.intervalRes
import ru.haykor.carmanager.feature.reminders.REMINDER_CHANNEL_ID
import ru.haykor.carmanager.feature.reminders.component.*

@Composable
fun RemindersSettingsScreen(component: RemindersSettingsComponent, modifier: Modifier = Modifier) {
    val state by component.state.subscribeAsState()
    val context = LocalContext.current
    val notificationsEnabled = rememberNotificationsEnabledState()
    var permissionRequestInFlight by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionRequestInFlight = false
        notificationsEnabled.value = areNotificationsEnabled(context)
        component.accept(RemindersSettingsIntent.NotificationPermissionResult)
    }

    ObserveAsEvents(component.events) { event ->
        when (event) {
            RemindersSettingsEvent.RuleEnabled -> {
                if (!permissionRequestInFlight &&
                    shouldRequestNotificationPermission(context, notificationsEnabled.value)
                ) {
                    permissionRequestInFlight = true
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            is RemindersSettingsEvent.SaveFailed -> {
                Toast.makeText(context, getString(event.error.toMessageRes()), Toast.LENGTH_SHORT).show()
            }
        }
    }

    RemindersSettingsContent(
        state = state,
        notificationsEnabled = notificationsEnabled.value,
        onIntent = component::accept,
        onOpenNotificationSettings = { context.startActivity(notificationSettingsIntent(context)) },
        modifier = modifier
    )
}

@Composable
internal fun RemindersSettingsContent(
    state: RemindersSettingsState,
    notificationsEnabled: Boolean,
    onIntent: (RemindersSettingsIntent) -> Unit,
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
                navigationIcon = {
                    IconButton(onClick = { onIntent(RemindersSettingsIntent.BackClicked) }) {
                        Icon(
                            painter = painterResource(Res.drawable.chevron_left),
                            contentDescription = stringResource(Res.string.go_back)
                        )
                    }
                },
                title = { Text(stringResource(Res.string.settings_reminder_rules)) }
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
            if (!notificationsEnabled) {
                item(key = "notifications_off") {
                    NotificationsOffBanner(onOpenSettings = onOpenNotificationSettings)
                }
            }

            itemsIndexed(state.rows, key = { _, row -> row.category.id.value }) { index, row ->
                ReminderRuleRow(
                    row = row,
                    distanceUnit = state.distanceUnit,
                    shapes = cmSegmentedShape(index, state.rows.size),
                    onEdit = { onIntent(RemindersSettingsIntent.EditClicked(row.category.id)) },
                    onToggle = { enabled -> onIntent(RemindersSettingsIntent.Toggled(row.category.id, enabled)) }
                )
            }
        }
    }

    state.editor?.let { editor ->
        ReminderRuleEditor(
            editor = editor,
            distanceUnit = state.distanceUnit,
            onIntent = onIntent
        )
    }
}

@Composable
private fun ReminderRuleRow(
    row: CategoryRuleRow,
    distanceUnit: DistanceUnit,
    shapes: ListItemShapes,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val spacing = LocalSpacing.current
    val enabled = row.pendingSave == null
    val checked = row.rule?.enabled == true

    SegmentedListItem(
        onClick = { onToggle(!checked) },
        shapes = shapes,
        enabled = enabled,
        supportingContent = { Text(intervalSummary(row.rule, distanceUnit)) },
        trailingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Switch(checked = checked, onCheckedChange = null, enabled = enabled)
                IconButton(onClick = onEdit, enabled = enabled) {
                    Icon(
                        painter = painterResource(Res.drawable.edit),
                        contentDescription = stringResource(Res.string.settings_edit_reminder_rule, row.category.name)
                    )
                }
            }
        },
        verticalAlignment = Alignment.CenterVertically,
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
    ) {
        Text(row.category.name)
    }
}

@Composable
internal fun intervalSummary(rule: ReminderRule?, distanceUnit: DistanceUnit): String {
    val km = rule?.intervalKm
    val months = rule?.intervalMonths
    return when {
        km != null && months != null -> listOf(
            stringResource(distanceUnit.intervalRes(), formatNumber(km)),
            stringResource(Res.string.settings_interval_months, months)
        ).joinToString(stringResource(Res.string.settings_interval_separator))

        km != null -> stringResource(distanceUnit.intervalRes(), formatNumber(km))

        months != null -> stringResource(Res.string.settings_interval_months, months)

        else -> stringResource(Res.string.settings_interval_not_set)
    }
}

@Composable
private fun NotificationsOffBanner(onOpenSettings: () -> Unit) {
    SegmentedListItem(
        shapes = cmSegmentedShape(0, 1),
        supportingContent = { Text(stringResource(Res.string.settings_notifications_off_description)) },
        trailingContent = {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(Res.string.settings_open_notification_settings))
            }
        },
        verticalAlignment = Alignment.CenterVertically,
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Text(stringResource(Res.string.settings_notifications_off))
    }
}

@Composable
private fun ReminderRuleEditor(
    editor: ReminderRuleEditorState,
    distanceUnit: DistanceUnit,
    onIntent: (RemindersSettingsIntent) -> Unit
) {
    ReminderRuleDialog(
        title = editor.categoryName,
        intervalKm = editor.intervalKm,
        intervalMonths = editor.intervalMonths,
        distanceUnit = distanceUnit,
        error = editor.error?.let { stringResource(it.toMessageRes()) },
        isSaving = editor.isSaving,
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

/** Mirrors ReminderNotifier: a missing reminder channel counts as enabled, a blocked channel does not. */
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
