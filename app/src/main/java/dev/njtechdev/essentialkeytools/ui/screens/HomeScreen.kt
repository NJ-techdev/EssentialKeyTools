package dev.njtechdev.essentialkeytools.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.njtechdev.essentialkeytools.R
import dev.njtechdev.essentialkeytools.actions.KeyAction
import dev.njtechdev.essentialkeytools.core.KeyGesture
import dev.njtechdev.essentialkeytools.settings.LockMode
import kotlinx.coroutines.delay
import kotlin.random.Random

import dev.njtechdev.essentialkeytools.service.EssentialKeyDetectionService
import dev.njtechdev.essentialkeytools.settings.Preset
import dev.njtechdev.essentialkeytools.settings.PresetState
import dev.njtechdev.essentialkeytools.settings.SettingsRepository
import dev.njtechdev.essentialkeytools.ui.AppLabelResolver
import dev.njtechdev.essentialkeytools.ui.UiLabels
import dev.njtechdev.essentialkeytools.ui.screenContentPadding
import dev.njtechdev.essentialkeytools.ui.components.NothingButton
import dev.njtechdev.essentialkeytools.ui.components.NothingCard
import dev.njtechdev.essentialkeytools.ui.components.NothingSectionLabel
import dev.njtechdev.essentialkeytools.ui.components.StatusDot
import dev.njtechdev.essentialkeytools.ui.theme.EssentialKeyToolsTheme

import kotlinx.coroutines.launch

private val SCREEN_PADDING = 24.dp
private val TITLE_TO_CONTENT_GAP = 32.dp
private val CARD_GAP = 16.dp
private val LABEL_GAP = 12.dp
private val DOT_TO_TEXT_GAP = 12.dp
private val GESTURE_ROW_GAP = 4.dp
private val STATUS_TO_ACTION_GAP = 16.dp
private val DISCLOSURE_GAP = 12.dp
private val MODE_SEGMENT_WIDTH = 120.dp
private val BOTTOM_PADDING = 96.dp

/**
 * The main control panel. Surfaces live service and single-press-unlock status, one row per
 * gesture showing its mapped action (tap to reassign), and the preset list with a manage action.
 * Gestures are shown per lock mode via the Locked/Unlocked toggle; the action picker is reached by
 * tapping a row with the mode of that row's map.
 */
@Composable
fun HomeScreen(
    onEditGesture: (LockMode, KeyGesture) -> Unit,
    onUnlockWizard: () -> Unit,
    systemBarsPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { SettingsRepository.getInstance(context) }
    val presetState by repository.presetState.collectAsState(PresetState.DEFAULT)
    var mode by rememberSaveable { mutableStateOf(LockMode.LOCKED) }
    var showPresetSheet by rememberSaveable { mutableStateOf(false) }
    var showCreatePresetDialog by rememberSaveable { mutableStateOf(false) }
    var showAccessibilityDisclosure by rememberSaveable { mutableStateOf(false) }
    val serviceRunningState = rememberServiceRunningState()

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureScreen(
            onBackWithoutAccessibility = {
                showAccessibilityDisclosure = false
                Toast.makeText(
                    context,
                    R.string.a11y_disclosure_back_declined,
                    Toast.LENGTH_SHORT
                ).show()
            },
            onContinueWithoutAccessibility = { showAccessibilityDisclosure = false },
            onUseAccessibility = {
                showAccessibilityDisclosure = false
                openAccessibilitySettings(context)
            },
            systemBarsPadding = systemBarsPadding,
            modifier = modifier
        )
        return
    }

    val coroutineScope = rememberCoroutineScope()

    // Padding sits inside the scroll so the black canvas extends under the bars and the last card
    // clears the nav bar as the content scrolls past it.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(screenContentPadding(systemBarsPadding, SCREEN_PADDING))
    ) {
        Text(
            text = stringResource(R.string.app_title),
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(TITLE_TO_CONTENT_GAP))

        ServiceStatusCard(
            serviceRunning = serviceRunningState,
            onRequestOpenSettings = { showAccessibilityDisclosure = true }
        )
        Spacer(modifier = Modifier.height(CARD_GAP))
        GesturesCard(
            mode = mode,
            preset = presetState.active,
            onModeChange = { mode = it },
            onEditGesture = onEditGesture
        )
        Spacer(modifier = Modifier.height(CARD_GAP))
        PresetsCard(
            presetState = presetState,
            onManagePresets = { showPresetSheet = true }
        )
        // Bottom padding clears the floating nav bar.
        Spacer(modifier = Modifier.height(BOTTOM_PADDING))
    }

    if (showPresetSheet) {
        PresetSheet(
            presetState = presetState,
            onSelectPreset = { id ->
                coroutineScope.launch { repository.setActivePreset(id) }
                showPresetSheet = false
            },
            onNewPreset = { showCreatePresetDialog = true },
            onDismiss = { showPresetSheet = false }
        )
    }

    if (showCreatePresetDialog) {
        NewPresetDialog(
            repository = repository,
            onCreated = {
                showCreatePresetDialog = false
                showPresetSheet = false
            },
            onDismiss = { showCreatePresetDialog = false }
        )
    }
}

// ---------------------------------------------------------------------------
// Service / unlock status cards (kept from the previous layout)
// ---------------------------------------------------------------------------

/**
 * Reads [EssentialKeyDetectionService.isRunning] and refreshes it whenever the screen resumes so
 * the status is current after the user returns from the system accessibility settings.
 */
@Composable
private fun rememberServiceRunningState(): Boolean {
    var running by remember { mutableStateOf(EssentialKeyDetectionService.isRunning) }
    OnResume { running = EssentialKeyDetectionService.isRunning }
    return running
}

@Composable
private fun OnResume(onResume: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun ServiceStatusCard(
    serviceRunning: Boolean,
    onRequestOpenSettings: () -> Unit
) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.section_service))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(active = serviceRunning)
            Spacer(modifier = Modifier.width(DOT_TO_TEXT_GAP))
            Text(
                text = stringResource(
                    if (serviceRunning) R.string.service_running else R.string.service_not_running
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (!serviceRunning) {
            DisabledServiceControls(onRequestOpenSettings = onRequestOpenSettings)
        }
    }
}

/** The service is off: explain the system-settings path and request consent before opening it. */
@Composable
private fun DisabledServiceControls(
    onRequestOpenSettings: () -> Unit
) {
    Spacer(modifier = Modifier.height(STATUS_TO_ACTION_GAP))
    Text(
        text = stringResource(R.string.a11y_settings_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(DISCLOSURE_GAP))
    NothingButton(
        text = stringResource(R.string.action_open_accessibility_settings),
        onClick = onRequestOpenSettings,
        modifier = Modifier.fillMaxWidth()
    )
}

// ---------------------------------------------------------------------------
// Gestures card (mode toggle + one row per gesture)
// ---------------------------------------------------------------------------

@Composable
private fun GesturesCard(
    mode: LockMode,
    preset: Preset,
    onModeChange: (LockMode) -> Unit,
    onEditGesture: (LockMode, KeyGesture) -> Unit
) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.gestures_section_label))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        ModeToggle(mode = mode, onModeChange = onModeChange)
        Spacer(modifier = Modifier.height(STATUS_TO_ACTION_GAP))
        Column(verticalArrangement = Arrangement.spacedBy(GESTURE_ROW_GAP)) {
            for (gesture in KeyGesture.entries) {
                GestureRow(
                    gesture = gesture,
                    action = preset.mapFor(mode).actionFor(gesture),
                    onClick = { onEditGesture(mode, gesture) }
                )
            }
        }
    }
}

/** Two-segment pill toggle: the selected segment is a filled light pill with dark text. */
@Composable
private fun ModeToggle(mode: LockMode, onModeChange: (LockMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
        ModeSegment(
            label = stringResource(R.string.mode_locked),
            selected = mode == LockMode.LOCKED,
            onClick = { onModeChange(LockMode.LOCKED) }
        )
        ModeSegment(
            label = stringResource(R.string.mode_unlocked),
            selected = mode == LockMode.UNLOCKED,
            onClick = { onModeChange(LockMode.UNLOCKED) }
        )
    }
}

@Composable
private fun ModeSegment(label: String, selected: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetColor = if (selected || isPressed) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val animatedBackgroundColor by animateColorAsState(targetColor, label = "backgroundColor")

    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    
    Box(
        modifier = Modifier
            .width(MODE_SEGMENT_WIDTH)
            .clip(RoundedCornerShape(50))
            .background(animatedBackgroundColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor
        )
    }
}

@Composable
private fun GestureRow(
    gesture: KeyGesture,
    action: KeyAction,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(UiLabels.gestureLabelRes(gesture)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        ActionLabel(action = action, context = context)
    }
}

// ---------------------------------------------------------------------------
// Presets card + preset sheet
// ---------------------------------------------------------------------------

@Composable
private fun PresetsCard(
    presetState: PresetState,
    onManagePresets: () -> Unit
) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.presets_section_label))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Text(
            text = stringResource(R.string.preset_active_format, presetState.active.name),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(STATUS_TO_ACTION_GAP))
        NothingButton(
            text = stringResource(R.string.manage_presets),
            onClick = onManagePresets,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetSheet(
    presetState: PresetState,
    onSelectPreset: (String) -> Unit,
    onNewPreset: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            for (preset in presetState.presets) {
                PresetRow(
                    preset = preset,
                    selected = preset.id == presetState.activePresetId,
                    onClick = { onSelectPreset(preset.id) }
                )
            }
            NothingButton(
                text = stringResource(R.string.new_preset),
                onClick = onNewPreset,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PresetRow(
    preset: Preset,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = preset.name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        if (selected) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

@Composable
private fun NewPresetDialog(
    repository: SettingsRepository,
    onCreated: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_preset)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.preset_name_hint)) },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            NothingButton(
                text = stringResource(R.string.create),
                onClick = {
                    if (name.trim().isNotEmpty()) {
                        coroutineScope.launch {
                            repository.createPreset(name)
                            onCreated()
                        }
                    }
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            )
        },
        dismissButton = {
            NothingButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    )
}

// ---------------------------------------------------------------------------
// Shared action label rendering
// ---------------------------------------------------------------------------

@Composable
internal fun ActionLabel(action: KeyAction, context: Context) {
    if (action == KeyAction.None) {
        Text(
            text = stringResource(R.string.action_none_caption),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val label = when (action) {
        is KeyAction.LaunchApp -> AppLabelResolver.labelFor(context, action.packageName)
        else -> stringResource(UiLabels.builtInActionLabelRes(action.id))
    }
    ScrambleDecodeText(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun ScrambleDecodeText(
    text: String,
    style: TextStyle,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val animationScale = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        )
    } catch (e: Exception) {
        1f
    }

    if (animationScale == 0f) {
        Text(
            text = text,
            style = style,
            color = color,
            modifier = modifier,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false
        )
        return
    }

    var displayedText by remember(text) { mutableStateOf("") }
    val pool = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789#$%&*@"
    
    LaunchedEffect(text) {
        val totalDuration = 320L
        val tickDuration = 30L
        val startTime = System.currentTimeMillis()
        
        while (System.currentTimeMillis() - startTime < totalDuration) {
            val progress = (System.currentTimeMillis() - startTime).toFloat() / totalDuration
            val decodedLength = (text.length * progress).toInt()
            
            val sb = StringBuilder()
            for (i in text.indices) {
                if (i < decodedLength) {
                    sb.append(text[i])
                } else if (text[i] == ' ') {
                    sb.append(' ')
                } else {
                    sb.append(pool[Random.nextInt(pool.length)])
                }
            }
            displayedText = sb.toString()
            delay(tickDuration)
        }
        displayedText = text
    }
    
    Text(
        text = displayedText,
        style = style,
        color = color,
        modifier = modifier,
        textAlign = TextAlign.End,
        maxLines = 1,
        softWrap = false
    )
}

// ---------------------------------------------------------------------------
// Accessibility settings helpers (kept)
// ---------------------------------------------------------------------------

private const val HIGHLIGHT_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
private const val HIGHLIGHT_SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"

/**
 * Opens the accessibility settings, best-effort highlighting our service via the settings-highlight
 * extras. Those extras are undocumented and rejected on some OEM builds, so a failure falls back to
 * the plain accessibility settings intent.
 */
internal fun openAccessibilitySettings(context: Context) {
    val serviceComponent = ComponentName(
        context,
        EssentialKeyDetectionService::class.java
    ).flattenToString()
    val highlighted = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        putExtra(HIGHLIGHT_FRAGMENT_ARG_KEY, serviceComponent)
        val highlightBundle = android.os.Bundle()
        highlightBundle.putString(HIGHLIGHT_FRAGMENT_ARG_KEY, serviceComponent)
        highlightBundle.putString(HIGHLIGHT_SHOW_FRAGMENT_ARGS, HIGHLIGHT_SHOW_FRAGMENT_ARGS)
    }
    try {
        context.startActivity(highlighted)
    } catch (error: android.content.ActivityNotFoundException) {
        openPlainAccessibilitySettings(context)
    }
}

private fun openPlainAccessibilitySettings(context: Context) {
    val plain = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    plain.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(plain)
    } catch (error: android.content.ActivityNotFoundException) {
        Toast.makeText(context, R.string.a11y_settings_body, Toast.LENGTH_LONG).show()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun HomeScreenPreview() {
    EssentialKeyToolsTheme {
        HomeScreen(
            onEditGesture = { _, _ -> },
            onUnlockWizard = {},
        )
    }
}
