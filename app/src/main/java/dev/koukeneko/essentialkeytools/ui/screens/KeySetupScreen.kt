package dev.koukeneko.essentialkeytools.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.koukeneko.essentialkeytools.R
import dev.koukeneko.essentialkeytools.core.KeyGesture
import dev.koukeneko.essentialkeytools.service.KeyEventStream
import dev.koukeneko.essentialkeytools.service.ObservedGesture
import dev.koukeneko.essentialkeytools.service.ObservedKeyEvent
import dev.koukeneko.essentialkeytools.settings.LockMode
import dev.koukeneko.essentialkeytools.settings.Preset
import dev.koukeneko.essentialkeytools.settings.PresetState
import dev.koukeneko.essentialkeytools.settings.SettingsRepository
import dev.koukeneko.essentialkeytools.ui.UiLabels
import dev.koukeneko.essentialkeytools.ui.components.NothingButton
import dev.koukeneko.essentialkeytools.ui.components.NothingCard
import dev.koukeneko.essentialkeytools.ui.components.NothingSectionLabel
import dev.koukeneko.essentialkeytools.ui.screenContentPadding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val SCREEN_PADDING = 24.dp
private val TITLE_TO_CONTENT_GAP = 32.dp
private val CARD_GAP = 16.dp
private val LABEL_GAP = 12.dp
private val ROW_GAP = 8.dp
private val LOG_ROW_GAP = 6.dp

// The live log is a verification harness, not history: keep only the most recent entries.
private const val MAX_LOG_ENTRIES = 20

/**
 * "Press your Essential Key" learning flow. Turns on detection mode so the service streams every
 * key press, shows the most recent captured event, and lets the user save its scanCode.
 */
@Composable
fun KeySetupScreen(
    onEditGesture: (LockMode, KeyGesture) -> Unit,
    systemBarsPadding: PaddingValues = PaddingValues(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { SettingsRepository.getInstance(context) }
    val coroutineScope = rememberCoroutineScope()

    var capturedEvent by remember { mutableStateOf<ObservedKeyEvent?>(null) }
    var savedScanCode by remember { mutableStateOf<Int?>(null) }
    var justSaved by remember { mutableStateOf(false) }

    val recentEvents = remember { mutableStateListOf<ObservedKeyEvent>() }
    val recentGestures = remember { mutableStateListOf<ObservedGesture>() }

    DisposableEffect(Unit) {
        KeyEventStream.actionExecutionSuppressed = true
        onDispose { KeyEventStream.actionExecutionSuppressed = false }
    }

    // Detection mode must be on only while this screen is visible; toggle it around the effect.
    DetectionModeEffect { event ->
        capturedEvent = event
        justSaved = false
    }

    LaunchedEffect(Unit) {
        repository.essentialKeyScanCode.collectLatest { scanCode -> savedScanCode = scanCode }
    }
    LaunchedEffect(Unit) {
        KeyEventStream.rawKeyEvents.collectLatest { event ->
            prependCapped(recentEvents, event)
        }
    }
    LaunchedEffect(Unit) {
        KeyEventStream.classifiedGestures.collectLatest { gesture ->
            prependCapped(recentGestures, gesture)
        }
    }

    val presetState by repository.presetState.collectAsState(initial = PresetState.DEFAULT)
    val activePreset = presetState.active

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(screenContentPadding(systemBarsPadding, SCREEN_PADDING))
    ) {
        Text(
            text = stringResource(R.string.setup_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(TITLE_TO_CONTENT_GAP))

        PromptCard(capturedEvent = capturedEvent)
        Spacer(modifier = Modifier.height(CARD_GAP))
        SavedScanCodeCard(savedScanCode = savedScanCode, justSaved = justSaved)
        Spacer(modifier = Modifier.height(CARD_GAP))

        val captured = capturedEvent
        if (captured != null) {
            NothingButton(
                text = stringResource(R.string.setup_confirm),
                onClick = {
                    coroutineScope.launch {
                        repository.setEssentialKeyScanCode(captured.scanCode)
                        justSaved = true
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(CARD_GAP))
        GestureMappingCard(
            activePreset = activePreset,
            onEditGesture = { _, gesture -> onEditGesture(LockMode.UNLOCKED, gesture) }
        )
        Spacer(modifier = Modifier.height(CARD_GAP))
        GestureLogCard(recentGestures = recentGestures)
        Spacer(modifier = Modifier.height(CARD_GAP))
        EventLogCard(recentEvents = recentEvents)
    }
}

private fun <T> prependCapped(target: MutableList<T>, item: T) {
    target.add(0, item)
    while (target.size > MAX_LOG_ENTRIES) {
        target.removeAt(target.size - 1)
    }
}

@Composable
private fun GestureMappingCard(
    activePreset: Preset,
    onEditGesture: (LockMode, KeyGesture) -> Unit
) {
    val context = LocalContext.current
    val unlockedMap = activePreset.mapFor(LockMode.UNLOCKED)
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.test_edit_mapping))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Column(verticalArrangement = Arrangement.spacedBy(LOG_ROW_GAP)) {
            for (gesture in KeyGesture.entries) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = { onEditGesture(LockMode.UNLOCKED, gesture) }),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(UiLabels.gestureLabelRes(gesture)),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    ActionLabel(action = unlockedMap.actionFor(gesture), context = context)
                }
            }
        }
    }
}

@Composable
private fun GestureLogCard(recentGestures: List<ObservedGesture>) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.test_section_gestures))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        if (recentGestures.isEmpty()) {
            EmptyLogText()
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(LOG_ROW_GAP)) {
                for (observed in recentGestures) {
                    Text(
                        text = stringResource(UiLabels.gestureLabelRes(observed.gesture)),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }
    }
}

@Composable
private fun EventLogCard(recentEvents: List<ObservedKeyEvent>) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.test_section_events))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        if (recentEvents.isEmpty()) {
            EmptyLogText()
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(LOG_ROW_GAP)) {
                for (event in recentEvents) {
                    EventLogRow(event)
                }
            }
        }
    }
}

@Composable
private fun EventLogRow(event: ObservedKeyEvent) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.setup_scan_code) + " " + event.scanCode,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = stringResource(R.string.setup_key_code) + " " + event.keyCode,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyLogText() {
    Text(
        text = stringResource(R.string.test_empty),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PromptCard(capturedEvent: ObservedKeyEvent?) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.setup_prompt))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        if (capturedEvent == null) {
            Text(
                text = stringResource(R.string.setup_waiting),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            CapturedEventRows(capturedEvent)
        }
    }
}

@Composable
private fun CapturedEventRows(event: ObservedKeyEvent) {
    Column(verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
        LabelValueRow(
            label = stringResource(R.string.setup_key_code),
            value = event.keyCode.toString()
        )
        LabelValueRow(
            label = stringResource(R.string.setup_scan_code),
            value = event.scanCode.toString()
        )
    }
}

@Composable
private fun SavedScanCodeCard(savedScanCode: Int?, justSaved: Boolean) {
    NothingCard(modifier = Modifier.fillMaxWidth()) {
        NothingSectionLabel(text = stringResource(R.string.setup_current_scan_code))
        Spacer(modifier = Modifier.height(LABEL_GAP))
        Text(
            text = savedScanCode?.toString() ?: "—",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (justSaved) {
            Spacer(modifier = Modifier.height(LABEL_GAP))
            Text(
                text = stringResource(R.string.setup_saved),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LabelValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}
