package dev.njtechdev.essentialkeytools.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import dev.njtechdev.essentialkeytools.R
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_COLOR
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_INSET_PX
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX
import dev.njtechdev.essentialkeytools.settings.DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT
import dev.njtechdev.essentialkeytools.settings.KeyPressAnimationPosition
import dev.njtechdev.essentialkeytools.settings.MAX_KEY_PRESS_ANIMATION_INSET_PX
import dev.njtechdev.essentialkeytools.settings.MAX_KEY_PRESS_ANIMATION_SIZE_PX
import dev.njtechdev.essentialkeytools.settings.MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT
import dev.njtechdev.essentialkeytools.settings.MIN_KEY_PRESS_ANIMATION_INSET_PX
import dev.njtechdev.essentialkeytools.settings.MIN_KEY_PRESS_ANIMATION_SIZE_PX
import dev.njtechdev.essentialkeytools.settings.MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT
import dev.njtechdev.essentialkeytools.settings.Preset
import dev.njtechdev.essentialkeytools.settings.PresetState
import dev.njtechdev.essentialkeytools.settings.SettingsRepository
import dev.njtechdev.essentialkeytools.service.KeyPressOverlayService
import dev.njtechdev.essentialkeytools.ui.components.NothingButton
import dev.njtechdev.essentialkeytools.ui.components.NothingCard
import dev.njtechdev.essentialkeytools.ui.components.NothingSectionLabel
import dev.njtechdev.essentialkeytools.ui.screenContentPadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SCREEN_PADDING = 24.dp
private val TITLE_TO_CONTENT_GAP = 32.dp
private val CARD_GAP = 16.dp
private val LABEL_GAP = 12.dp
private val ROW_GAP = 4.dp
private val DELETE_SLIDE_DURATION_MS = 300
private val DELETE_DIALOG_DISMISS_DELAY_MS = 150
private val STATUS_TO_ACTION_GAP = 16.dp
private val BUTTON_GAP = 12.dp
private val RADIO_TO_TEXT_GAP = 12.dp

@Composable
fun PresetsAnimationScreen(
    systemBarsPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { SettingsRepository.getInstance(context) }
    val presetState by repository.presetState.collectAsState(initial = PresetState.DEFAULT)
    val keyPressAnimationEnabled by repository.keyPressAnimationEnabled.collectAsState(initial = true)
    val keyPressAnimationSizePx by repository.keyPressAnimationSizePx.collectAsState(initial = DEFAULT_KEY_PRESS_ANIMATION_SIZE_PX)
    val keyPressAnimationPosition by repository.keyPressAnimationPosition.collectAsState(initial = KeyPressAnimationPosition.LEFT)
    val keyPressAnimationInsetPx by repository.keyPressAnimationInsetPx.collectAsState(initial = DEFAULT_KEY_PRESS_ANIMATION_INSET_PX)
    val keyPressAnimationVerticalPositionPct by repository.keyPressAnimationVerticalPositionPct.collectAsState(initial = DEFAULT_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT)
    val keyPressAnimationColor by repository.keyPressAnimationColor.collectAsState(initial = DEFAULT_KEY_PRESS_ANIMATION_COLOR)
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(screenContentPadding(systemBarsPadding, SCREEN_PADDING))
    ) {
        Text(
            text = stringResource(R.string.action_presets_animation),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(TITLE_TO_CONTENT_GAP))

        PresetsManagementCard(
            presetState = presetState,
            onRename = { id, newName ->
                coroutineScope.launch { repository.renamePreset(id, newName) }
            },
            onDelete = { id ->
                coroutineScope.launch { repository.deletePreset(id) }
            }
        )
        Spacer(modifier = Modifier.height(CARD_GAP))
        KeyPressAnimationCard(
            enabled = keyPressAnimationEnabled,
            sizePx = keyPressAnimationSizePx,
            insetPx = keyPressAnimationInsetPx,
            verticalPositionPct = keyPressAnimationVerticalPositionPct,
            position = keyPressAnimationPosition,
            color = keyPressAnimationColor,
            onChange = { enabled ->
                coroutineScope.launch { repository.setKeyPressAnimationEnabled(enabled) }
            },
            onSizePxChange = { px ->
                coroutineScope.launch { repository.setKeyPressAnimationSizePx(px) }
            },
            onInsetPxChange = { px ->
                coroutineScope.launch { repository.setKeyPressAnimationInsetPx(px) }
            },
            onVerticalPositionPctChange = { pct ->
                coroutineScope.launch { repository.setKeyPressAnimationVerticalPositionPct(pct) }
            },
            onPositionChange = { position ->
                coroutineScope.launch { repository.setKeyPressAnimationPosition(position) }
            },
            onColorChange = { color ->
                coroutineScope.launch { repository.setKeyPressAnimationColor(color) }
            }
        )
    }
}

/** Lets the user rename or delete stored gesture presets. The active preset cannot be deleted. */
@Composable
private fun PresetsManagementCard(
    presetState: PresetState,
    onRename: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var renameDialogId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameName by rememberSaveable { mutableStateOf("") }
    var deleteDialogId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteName by rememberSaveable { mutableStateOf("") }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var animatingDeleteId by remember { mutableStateOf<String?>(null) }

    // After the delete dialog is dismissed, start the slide-out animation.
    LaunchedEffect(pendingDeleteId) {
        if (pendingDeleteId != null) {
            coroutineScope.launch {
                delay(DELETE_DIALOG_DISMISS_DELAY_MS.toLong())
                if (pendingDeleteId != null) {
                    animatingDeleteId = pendingDeleteId
                    pendingDeleteId = null
                }
            }
        }
    }

    // Once the slide-out animation finishes, actually delete the preset.
    LaunchedEffect(animatingDeleteId) {
        if (animatingDeleteId != null) {
            coroutineScope.launch {
                delay(DELETE_SLIDE_DURATION_MS.toLong())
                if (animatingDeleteId != null) {
                    onDelete(animatingDeleteId!!)
                    animatingDeleteId = null
                }
            }
        }
    }

    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.presets_section_label))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Column(verticalArrangement = Arrangement.spacedBy(LABEL_GAP)) {
            for (preset in presetState.presets) {
                val active = preset.id == presetState.activePresetId
                val isDeleting = preset.id == animatingDeleteId
                PresetRowItem(
                    preset = preset,
                    active = active,
                    isDeleting = isDeleting,
                    onRenameClick = {
                        renameDialogId = preset.id
                        renameName = preset.name
                    },
                    onDeleteClick = {
                        deleteDialogId = preset.id
                        deleteName = preset.name
                    }
                )
            }
        }
    }

    if (renameDialogId != null) {
        AlertDialog(
            onDismissRequest = { renameDialogId = null },
            title = { Text(stringResource(R.string.preset_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameName,
                    onValueChange = { renameName = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.preset_name_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                NothingButton(
                    text = stringResource(R.string.action_rename),
                    onClick = {
                        val trimmed = renameName.trim()
                        if (trimmed.isNotBlank()) {
                            onRename(renameDialogId!!, trimmed)
                            renameDialogId = null
                        }
                    },
                    enabled = renameName.trim().isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                NothingButton(
                    text = stringResource(R.string.cancel),
                    onClick = { renameDialogId = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        )
    }

    if (deleteDialogId != null) {
        AlertDialog(
            onDismissRequest = { deleteDialogId = null },
            title = { Text(stringResource(R.string.preset_delete_title)) },
            text = { Text(stringResource(R.string.preset_delete_confirm, deleteName)) },
            confirmButton = {
                NothingButton(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        pendingDeleteId = deleteDialogId
                        deleteDialogId = null
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                NothingButton(
                    text = stringResource(R.string.cancel),
                    onClick = { deleteDialogId = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        )
    }
}

/** A single preset row that slides off with a red background when being deleted (Gmail style). */
@Composable
private fun PresetRowItem(
    preset: Preset,
    active: Boolean,
    isDeleting: Boolean,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
                Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .background(
                if (isDeleting) Color(0xFF800000) else Color.Transparent
            )
    ) {
        if (isDeleting) {
            Text(
                text = "\u274C",
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        AnimatedVisibility(
            visible = !isDeleting,
            modifier = Modifier.fillMaxWidth(),
            enter = fadeIn(),
            exit = (slideOutHorizontally(
                animationSpec = tween(
                    durationMillis = DELETE_SLIDE_DURATION_MS,
                    easing = LinearOutSlowInEasing
                )
            ) + fadeOut(
                animationSpec = tween(DELETE_SLIDE_DURATION_MS)
            ))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (active) {
                        Text(
                            text = stringResource(R.string.preset_active_marker),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(LABEL_GAP))
                    Row(horizontalArrangement = Arrangement.spacedBy(LABEL_GAP)) {
                        NothingButton(
                            text = stringResource(R.string.action_rename),
                            outlined = true,
                            onClick = onRenameClick,
                            modifier = Modifier.weight(1f)
                        )
                        NothingButton(
                            text = stringResource(R.string.action_delete),
                            outlined = true,
                            onClick = onDeleteClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/** Shows the key-press depression overlay animation on/off toggle, plus its size and position. */
@Composable
private fun KeyPressAnimationCard(
    enabled: Boolean,
    sizePx: Int,
    insetPx: Int,
    verticalPositionPct: Int,
    position: KeyPressAnimationPosition,
    color: Int,
    onChange: (Boolean) -> Unit,
    onSizePxChange: (Int) -> Unit,
    onInsetPxChange: (Int) -> Unit,
    onVerticalPositionPctChange: (Int) -> Unit,
    onPositionChange: (KeyPressAnimationPosition) -> Unit,
    onColorChange: (Int) -> Unit
) {
    val context = LocalContext.current
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                if (overlayGranted && enabled) {
                    KeyPressOverlayService.start(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.section_key_press_animation))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Text(
            text = stringResource(R.string.key_press_animation_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(LABEL_GAP))
        CheckboxOptionRow(
            label = stringResource(R.string.key_press_animation_enabled),
            checked = enabled,
            onCheckedChange = { newValue ->
                onChange(newValue)
                if (newValue && !Settings.canDrawOverlays(context)) {
                    openOverlayPermissionSettings(context)
                }
            }
        )
        if (enabled && !overlayGranted) {
            Spacer(modifier = Modifier.height(STATUS_TO_ACTION_GAP))
            Text(
                text = stringResource(R.string.overlay_permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(BUTTON_GAP))
            NothingButton(
                text = stringResource(R.string.action_open_overlay_settings),
                onClick = { openOverlayPermissionSettings(context) },
                outlined = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(STATUS_TO_ACTION_GAP))
        SizePxRow(
            sizePx = sizePx,
            onSizePxChange = onSizePxChange
        )
        Spacer(modifier = Modifier.height(BUTTON_GAP))
        InsetPxRow(
            insetPx = insetPx,
            onInsetPxChange = onInsetPxChange
        )
        Spacer(modifier = Modifier.height(BUTTON_GAP))
        VerticalPositionRow(
            positionPct = verticalPositionPct,
            onPositionPctChange = onVerticalPositionPctChange
        )
        Spacer(modifier = Modifier.height(BUTTON_GAP))
        PositionBezelRow(
            position = position,
            onPositionChange = onPositionChange
        )
        Spacer(modifier = Modifier.height(BUTTON_GAP))
        KeyPressColorRow(
            color = color,
            onColorChange = onColorChange
        )
    }
}

@Composable
private fun SizePxRow(
    sizePx: Int,
    onSizePxChange: (Int) -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.key_press_animation_size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.key_press_animation_size_value, sizePx),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = sizePx.toFloat(),
            onValueChange = { value ->
                onSizePxChange(value.coerceIn(MIN_KEY_PRESS_ANIMATION_SIZE_PX.toFloat()..MAX_KEY_PRESS_ANIMATION_SIZE_PX.toFloat()).toInt())
            },
            valueRange = MIN_KEY_PRESS_ANIMATION_SIZE_PX.toFloat()..MAX_KEY_PRESS_ANIMATION_SIZE_PX.toFloat(),
            steps = (MAX_KEY_PRESS_ANIMATION_SIZE_PX - MIN_KEY_PRESS_ANIMATION_SIZE_PX),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = sizePx.toString(),
                onValueChange = { text ->
                    val parsed = text.trim().toIntOrNull()
                    if (parsed != null) {
                        onSizePxChange(parsed.coerceIn(MIN_KEY_PRESS_ANIMATION_SIZE_PX, MAX_KEY_PRESS_ANIMATION_SIZE_PX))
                    }
                },
                modifier = Modifier.width(80.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "px",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InsetPxRow(
    insetPx: Int,
    onInsetPxChange: (Int) -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.key_press_animation_inset),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.key_press_animation_inset_value, insetPx),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = insetPx.toFloat(),
            onValueChange = { value ->
                onInsetPxChange(value.coerceIn(MIN_KEY_PRESS_ANIMATION_INSET_PX.toFloat()..MAX_KEY_PRESS_ANIMATION_INSET_PX.toFloat()).toInt())
            },
            valueRange = MIN_KEY_PRESS_ANIMATION_INSET_PX.toFloat()..MAX_KEY_PRESS_ANIMATION_INSET_PX.toFloat(),
            steps = (MAX_KEY_PRESS_ANIMATION_INSET_PX - MIN_KEY_PRESS_ANIMATION_INSET_PX),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = insetPx.toString(),
                onValueChange = { text ->
                    val parsed = text.trim().toIntOrNull()
                    if (parsed != null) {
                        onInsetPxChange(parsed.coerceIn(MIN_KEY_PRESS_ANIMATION_INSET_PX, MAX_KEY_PRESS_ANIMATION_INSET_PX))
                    }
                },
                modifier = Modifier.width(80.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "px",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VerticalPositionRow(
    positionPct: Int,
    onPositionPctChange: (Int) -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.key_press_animation_vertical_position),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.key_press_animation_vertical_position_value, positionPct),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = positionPct.toFloat(),
            onValueChange = { value ->
                onPositionPctChange(value.coerceIn(MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT.toFloat()..MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT.toFloat()).toInt())
            },
            valueRange = MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT.toFloat()..MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT.toFloat(),
            steps = (MAX_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT - MIN_KEY_PRESS_ANIMATION_VERTICAL_POSITION_PCT),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PositionBezelRow(
    position: KeyPressAnimationPosition,
    onPositionChange: (KeyPressAnimationPosition) -> Unit
) {
    Column {
        Text(
            text = stringResource(R.string.key_press_animation_position),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
        ) {
            PositionBezelCell(
                labelRes = R.string.key_press_animation_position_left,
                position = KeyPressAnimationPosition.LEFT,
                selected = position == KeyPressAnimationPosition.LEFT,
                onClick = { onPositionChange(KeyPressAnimationPosition.LEFT) }
            )
            PositionBezelCell(
                labelRes = R.string.key_press_animation_position_right,
                position = KeyPressAnimationPosition.RIGHT,
                selected = position == KeyPressAnimationPosition.RIGHT,
                onClick = { onPositionChange(KeyPressAnimationPosition.RIGHT) }
            )
        }
    }
}

@Composable
private fun PositionBezelCell(
    labelRes: Int,
    position: KeyPressAnimationPosition,
    selected: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor = if (selected) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun KeyPressColorRow(
    color: Int,
    onColorChange: (Int) -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.key_press_animation_color),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (color == 0xFF000000.toInt()) {
                    stringResource(R.string.key_press_animation_color_black)
                } else {
                    stringResource(R.string.key_press_animation_color_white)
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth()
        ) {
            ColorSwatch(
                color = 0xFFFFFFFF.toInt(),
                selected = color != 0xFF000000.toInt(),
                onClick = { onColorChange(0xFFFFFFFF.toInt()) }
            )
            ColorSwatch(
                color = 0xFF000000.toInt(),
                selected = color == 0xFF000000.toInt(),
                onClick = { onColorChange(0xFF000000.toInt()) }
            )
        }
    }
}

@Composable
private fun ColorSwatch(
    color: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val strokeColor = if (selected) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(color))
            .border(2.dp, strokeColor, CircleShape)
            .clickable(onClick = onClick)
    )
}

internal fun openOverlayPermissionSettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (error: android.content.ActivityNotFoundException) {
        Toast.makeText(context, R.string.overlay_permission_unavailable, Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun CheckboxOptionRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            )
            .padding(vertical = ROW_GAP),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = MaterialTheme.colorScheme.tertiary
            )
        )
        Spacer(modifier = Modifier.width(RADIO_TO_TEXT_GAP))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
