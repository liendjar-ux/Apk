package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.GeminiExpressionPreset
import com.example.ai.GeminiVoiceOption
import com.example.audio.LocalTtsInitState
import com.example.audio.LocalVoiceOption
import com.example.audio.RecordingState
import com.example.firebase.ScriptPresetDoc
import com.example.ui.CloudPresetsUiState
import com.example.ui.DeviceDiagnostics
import com.example.ui.StudioUiState
import com.example.ui.SynthesisPhase
import com.example.ui.TtsEngineMode
import com.example.ui.VoiceCharacterPreset
import com.example.ui.components.WaveformVisualizer
import com.example.ui.theme.MonoBadgeStyle
import com.example.ui.theme.MonoMetricStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    state: StudioUiState,
    ttsInitState: LocalTtsInitState,
    voices: List<LocalVoiceOption>,
    isPlayingSavedClip: Boolean,
    activePlaybackPath: String?,
    recordingState: RecordingState,
    diagnostics: DeviceDiagnostics,
    onEngineModeChange: (TtsEngineMode) -> Unit,
    onScriptChange: (String) -> Unit,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSelectPreset: (VoiceCharacterPreset) -> Unit,
    onDynamicIntonationChange: (Boolean) -> Unit,
    onResetAudioParams: () -> Unit,
    onOpenVoicePicker: () -> Unit,
    onDismissVoicePicker: () -> Unit,
    onSelectVoice: (LocalVoiceOption?) -> Unit,
    onOpenServerVoicePicker: () -> Unit,
    onDismissServerVoicePicker: () -> Unit,
    onSelectServerVoice: (String) -> Unit,
    onFetchServerVoices: () -> Unit,
    onToggleRecordSample: () -> Unit,
    onImportVoiceSample: (Uri) -> Unit,
    onPreviewSavedSample: () -> Unit,
    onClearSavedSample: () -> Unit,
    onUpdateSampleTranscript: (String) -> Unit,
    onOpenGeminiVoicePicker: () -> Unit,
    onDismissGeminiVoicePicker: () -> Unit,
    onSelectGeminiVoice: (GeminiVoiceOption) -> Unit,
    onSelectGeminiLanguage: (String) -> Unit,
    onSelectExpressionPreset: (GeminiExpressionPreset) -> Unit,
    onStyleInstructionChange: (String) -> Unit,
    onInsertExpressionTag: (String) -> Unit,
    onMultiSpeakerModeChange: (Boolean) -> Unit,
    onAddSpeaker: () -> Unit,
    onRemoveSpeaker: (String) -> Unit,
    onSpeakerNameChange: (String, String) -> Unit,
    onOpenSpeakerVoicePicker: (String) -> Unit,
    onInsertSpeakerCue: (String) -> Unit,
    onLoadSampleDialogue: () -> Unit,
    cloudPresetsState: CloudPresetsUiState,
    onOpenCloudPresets: () -> Unit,
    onDismissCloudPresets: () -> Unit,
    onOpenSaveCloudPreset: () -> Unit,
    onDismissSaveCloudPreset: () -> Unit,
    onSaveCloudPreset: (String) -> Unit,
    onLoadCloudPreset: (ScriptPresetDoc) -> Unit,
    onDeleteCloudPreset: (ScriptPresetDoc) -> Unit,
    onRetryInit: () -> Unit,
    onSpeakOrStop: () -> Unit,
    onSaveAudio: () -> Unit,
    onOpenServerSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val sampleId1 = stringResource(R.string.sample_id_1)
    val sampleId2 = stringResource(R.string.sample_id_2)
    val sampleEn1 = stringResource(R.string.sample_en_1)

    val charCount = state.scriptText.length
    val wordCount = remember(state.scriptText) {
        state.scriptText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StudioHeroHeader(
                primaryAbi = diagnostics.primaryAbi,
                engineMode = state.engineMode,
                ttsInitState = ttsInitState,
                isServerConfigured = state.serverConfig.isConfigured,
                onRetryInit = onRetryInit
            )

            EngineModeSwitch(
                selectedMode = state.engineMode,
                onSelectMode = onEngineModeChange
            )

            // Script Editor Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.script_label),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "$wordCount kata • $charCount kar",
                            style = MonoMetricStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        )
                    }

                    OutlinedTextField(
                        value = state.scriptText,
                        onValueChange = onScriptChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.script_placeholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 128.dp, max = 220.dp)
                            .testTag("script_input"),
                        shape = MaterialTheme.shapes.medium,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            cursorColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SampleChip(
                                label = "Contoh ID 1",
                                onClick = { onScriptChange(sampleId1) }
                            )
                            SampleChip(
                                label = "Contoh ID 2",
                                onClick = { onScriptChange(sampleId2) }
                            )
                            SampleChip(
                                label = "English",
                                onClick = { onScriptChange(sampleEn1) }
                            )
                        }

                        Row {
                            IconButton(
                                onClick = onOpenSaveCloudPreset,
                                modifier = Modifier.testTag("save_cloud_preset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Simpan naskah ke cloud",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = onOpenCloudPresets,
                                modifier = Modifier.testTag("open_cloud_presets_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = "Buka naskah cloud tersimpan",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clipText = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)?.coerceToText(context)?.toString()
                                    if (!clipText.isNullOrBlank()) {
                                        onScriptChange(clipText)
                                    }
                                },
                                modifier = Modifier.testTag("paste_script_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(R.string.action_paste),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (state.scriptText.isNotEmpty()) {
                                IconButton(
                                    onClick = { onScriptChange("") },
                                    modifier = Modifier.testTag("clear_script_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = stringResource(R.string.action_clear),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Waveform Monitor Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    when (state.synthesisPhase) {
                        SynthesisPhase.SPEAKING -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                        SynthesisPhase.SYNTHESIZING -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        SynthesisPhase.IDLE -> MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (state.synthesisPhase) {
                                            SynthesisPhase.SPEAKING -> MaterialTheme.colorScheme.secondary
                                            SynthesisPhase.SYNTHESIZING -> MaterialTheme.colorScheme.primary
                                            SynthesisPhase.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        }
                                    )
                            )
                            Text(
                                text = when (state.synthesisPhase) {
                                    SynthesisPhase.SPEAKING -> stringResource(R.string.status_speaking)
                                    SynthesisPhase.SYNTHESIZING -> stringResource(R.string.status_synthesizing)
                                    SynthesisPhase.IDLE -> when (state.engineMode) {
                                        TtsEngineMode.AI -> stringResource(R.string.status_ai_mode)
                                        TtsEngineMode.SERVER -> stringResource(R.string.status_server_mode)
                                        TtsEngineMode.CLONE -> "Mode voice cloning siap"
                                        TtsEngineMode.LOCAL -> stringResource(R.string.status_ready)
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = when (state.engineMode) {
                                TtsEngineMode.AI -> "WAV • 24KHZ"
                                TtsEngineMode.LOCAL -> "WAV • PCM"
                                else -> state.serverConfig.responseFormat.uppercase()
                            },
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    WaveformVisualizer(
                        phase = state.synthesisPhase,
                        isPlayingSavedClip = isPlayingSavedClip
                    )
                }
            }

            // Voice & Parameter Controls Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Kontrol Suara",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        TextButton(
                            onClick = onResetAudioParams,
                            modifier = Modifier.testTag("reset_params_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.action_reset))
                        }
                    }

                    // Voice Selector / AI Panel / Clone Panel Row
                    when (state.engineMode) {
                        TtsEngineMode.AI -> {
                            GeminiTtsPanel(
                                selectedVoiceId = state.geminiVoiceId,
                                selectedLanguageCode = state.geminiLanguageCode,
                                selectedExpression = state.selectedExpression,
                                styleInstruction = state.styleInstruction,
                                isMultiSpeaker = state.isMultiSpeaker,
                                speakers = state.speakers,
                                onOpenVoicePicker = onOpenGeminiVoicePicker,
                                onSelectLanguage = onSelectGeminiLanguage,
                                onSelectExpression = onSelectExpressionPreset,
                                onStyleInstructionChange = onStyleInstructionChange,
                                onInsertTag = onInsertExpressionTag,
                                onMultiSpeakerModeChange = onMultiSpeakerModeChange,
                                onAddSpeaker = onAddSpeaker,
                                onRemoveSpeaker = onRemoveSpeaker,
                                onSpeakerNameChange = onSpeakerNameChange,
                                onOpenSpeakerVoicePicker = onOpenSpeakerVoicePicker,
                                onInsertSpeakerCue = onInsertSpeakerCue,
                                onLoadSampleDialogue = onLoadSampleDialogue
                            )
                        }

                        TtsEngineMode.LOCAL -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(onClick = onOpenVoicePicker)
                                    .testTag("voice_picker_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.control_voice),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = state.selectedVoice?.let {
                                                "${it.displayName} • ${it.languageLabel}"
                                            } ?: stringResource(R.string.control_default_voice),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${voices.size}",
                                            style = MonoBadgeStyle,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = stringResource(R.string.action_choose_voice),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        TtsEngineMode.CLONE -> {
                            VoiceClonePanel(
                                serverConfigured = state.serverConfig.isConfigured,
                                cloneEndpoint = state.serverConfig.cloneEndpointPath,
                                samplePath = state.serverConfig.refSamplePath,
                                sampleName = state.serverConfig.refSampleName,
                                sampleTranscript = state.serverConfig.refSampleText,
                                recordingState = recordingState,
                                isPreviewPlaying = isPlayingSavedClip &&
                                    activePlaybackPath == state.serverConfig.refSamplePath &&
                                    state.serverConfig.refSamplePath.isNotBlank(),
                                onToggleRecord = onToggleRecordSample,
                                onImportAudio = onImportVoiceSample,
                                onPreviewSample = onPreviewSavedSample,
                                onClearSample = onClearSavedSample,
                                onTranscriptChange = onUpdateSampleTranscript,
                                onOpenServerSettings = onOpenServerSettings
                            )
                        }

                        TtsEngineMode.SERVER -> {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        if (state.serverConfig.isConfigured) {
                                            onOpenServerVoicePicker()
                                        } else {
                                            onOpenServerSettings()
                                        }
                                    }
                                    .testTag("server_voice_summary_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.control_server_voice),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (state.serverConfig.isConfigured) {
                                                "${state.serverConfig.voiceName.ifBlank { "default" }} • ${state.serverConfig.modelName.ifBlank { "api" }}"
                                            } else {
                                                "Belum dikonfigurasi — ketuk untuk atur URL"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (state.serverConfig.isConfigured) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = "Pengaturan server",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Gaya Karakter presets & Intonasi Dinamis (Local mode)
                    if (state.engineMode == TtsEngineMode.LOCAL) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Gaya Karakter Suara",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VoiceCharacterPreset.entries.forEach { preset ->
                                    val selected = state.selectedPreset == preset &&
                                        kotlin.math.abs(state.speechRate - preset.rate) < 0.02f &&
                                        kotlin.math.abs(state.pitch - preset.pitch) < 0.02f
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectPreset(preset) },
                                        label = {
                                            Text(
                                                text = preset.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("preset_chip_${preset.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Intonasi Dinamis",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Jeda napas & nada otomatis untuk kalimat tanya/seru",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = state.dynamicIntonation,
                                onCheckedChange = onDynamicIntonationChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                                ),
                                modifier = Modifier.testTag("dynamic_intonation_switch")
                            )
                        }
                    }

                    // Speed & Pitch sliders apply to Local / Clone / Server engines.
                    if (state.engineMode != TtsEngineMode.AI) {
                        ParameterSliderRow(
                            icon = Icons.Rounded.Speed,
                            label = stringResource(R.string.control_speed),
                            value = state.speechRate,
                            valueText = String.format("%.2fx", state.speechRate),
                            valueRange = 0.5f..2.0f,
                            onValueChange = onRateChange,
                            testTag = "speed_slider"
                        )

                        ParameterSliderRow(
                            icon = Icons.Rounded.GraphicEq,
                            label = stringResource(R.string.control_pitch),
                            value = state.pitch,
                            valueText = String.format("%.2fx", state.pitch),
                            valueRange = 0.5f..1.8f,
                            onValueChange = onPitchChange,
                            testTag = "pitch_slider"
                        )
                    }
                }
            }

            // Action Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val isBusy = state.synthesisPhase == SynthesisPhase.SYNTHESIZING
                val isSpeaking = state.synthesisPhase == SynthesisPhase.SPEAKING || isPlayingSavedClip

                Button(
                    onClick = onSpeakOrStop,
                    enabled = !isBusy || state.engineMode == TtsEngineMode.SERVER || state.engineMode == TtsEngineMode.AI,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSpeaking) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(54.dp)
                        .testTag("play_stop_button")
                ) {
                    AnimatedContent(
                        targetState = Triple(isBusy, isSpeaking, state.engineMode),
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "play_button_content"
                    ) { (busy, speaking, _) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            when {
                                busy -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Proses…",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                speaking -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_stop),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_play),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSaveAudio,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("save_wav_button")
                ) {
                    Icon(
                        imageVector = if (state.engineMode == TtsEngineMode.LOCAL) {
                            Icons.Rounded.AudioFile
                        } else {
                            Icons.Rounded.SaveAlt
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.engineMode == TtsEngineMode.LOCAL) {
                            stringResource(R.string.action_save_wav)
                        } else {
                            "Simpan"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }

    if (state.showSavePresetDialog) {
        val suggested = state.scriptText.trim().lineSequence().firstOrNull().orEmpty().take(36)
        SaveCloudPresetDialog(
            initialTitle = suggested,
            onDismiss = onDismissSaveCloudPreset,
            onConfirm = onSaveCloudPreset
        )
    }

    if (state.showCloudPresetsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissCloudPresets,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            CloudPresetsSheetContent(
                uiState = cloudPresetsState,
                onLoadPreset = onLoadCloudPreset,
                onDeletePreset = onDeleteCloudPreset
            )
        }
    }

    if (state.showGeminiVoicePicker) {
        val editingSpeaker = remember(state.editingSpeakerId, state.speakers) {
            state.editingSpeakerId?.let { id -> state.speakers.firstOrNull { it.id == id } }
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissGeminiVoicePicker,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            GeminiVoicePickerSheetContent(
                selectedVoiceId = editingSpeaker?.voiceId ?: state.geminiVoiceId,
                targetSpeakerName = editingSpeaker?.name?.ifBlank { "Pembicara" },
                onSelectVoice = onSelectGeminiVoice
            )
        }
    }

    if (state.showVoicePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissVoicePicker,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            VoicePickerSheetContent(
                voices = voices,
                selectedVoiceId = state.selectedVoice?.id,
                onSelectVoice = onSelectVoice
            )
        }
    }

    if (state.showServerVoicePicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissServerVoicePicker,
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            ServerVoicePickerSheetContent(
                currentVoice = state.serverConfig.voiceName,
                fetchedVoices = state.serverConfig.cachedServerVoices,
                isFetching = state.isFetchingServerVoices,
                onFetchVoices = onFetchServerVoices,
                onSelectVoice = onSelectServerVoice,
                onOpenSettings = {
                    onDismissServerVoicePicker()
                    onOpenServerSettings()
                }
            )
        }
    }
}

@Composable
private fun StudioHeroHeader(
    primaryAbi: String,
    engineMode: TtsEngineMode,
    ttsInitState: LocalTtsInitState,
    isServerConfigured: Boolean,
    onRetryInit: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_studio_wave_1798728352639)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AsyncImage(
            model = R.drawable.img_studio_wave_1798728352639,
            contentDescription = "Latar gelombang audio VoiceStudio",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.90f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.58f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = primaryAbi.uppercase(),
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                // Engine readiness pill
                when (engineMode) {
                    TtsEngineMode.AI -> {
                        StatusPill(
                            label = "GEMINI TTS",
                            color = MaterialTheme.colorScheme.primary,
                            icon = Icons.Rounded.AutoAwesome
                        )
                    }
                    TtsEngineMode.LOCAL -> {
                        when (ttsInitState) {
                            is LocalTtsInitState.Ready -> {
                                StatusPill(
                                    label = "TTS LOKAL OK",
                                    color = MaterialTheme.colorScheme.secondary,
                                    icon = Icons.Rounded.CheckCircle
                                )
                            }
                            is LocalTtsInitState.Initializing -> {
                                StatusPill(
                                    label = "MEMUAT…",
                                    color = MaterialTheme.colorScheme.tertiary,
                                    icon = Icons.Rounded.Refresh
                                )
                            }
                            is LocalTtsInitState.Error -> {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable(onClick = onRetryInit)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = "Coba ulang TTS",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "ULANG",
                                            style = MonoBadgeStyle,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                    TtsEngineMode.CLONE, TtsEngineMode.SERVER -> {
                        StatusPill(
                            label = if (isServerConfigured) "API SIAP" else "ATUR URL",
                            color = if (isServerConfigured) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            icon = Icons.Rounded.CloudQueue
                        )
                    }
                }
            }

            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.studio_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MonoBadgeStyle,
                color = color
            )
        }
    }
}

@Composable
private fun EngineModeSwitch(
    selectedMode: TtsEngineMode,
    onSelectMode: (TtsEngineMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            EngineTabButton(
                label = "AI",
                icon = Icons.Rounded.AutoAwesome,
                selected = selectedMode == TtsEngineMode.AI,
                onClick = { onSelectMode(TtsEngineMode.AI) },
                testTag = "engine_ai_tab",
                modifier = Modifier.weight(1f)
            )
            EngineTabButton(
                label = "Lokal",
                icon = Icons.Rounded.OfflineBolt,
                selected = selectedMode == TtsEngineMode.LOCAL,
                onClick = { onSelectMode(TtsEngineMode.LOCAL) },
                testTag = "engine_local_tab",
                modifier = Modifier.weight(1f)
            )
            EngineTabButton(
                label = "Clone",
                icon = Icons.Rounded.Mic,
                selected = selectedMode == TtsEngineMode.CLONE,
                onClick = { onSelectMode(TtsEngineMode.CLONE) },
                testTag = "engine_clone_tab",
                modifier = Modifier.weight(1f)
            )
            EngineTabButton(
                label = "Server",
                icon = Icons.Rounded.CloudQueue,
                selected = selectedMode == TtsEngineMode.SERVER,
                onClick = { onSelectMode(TtsEngineMode.SERVER) },
                testTag = "engine_server_tab",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EngineTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
        } else {
            null
        },
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SampleChip(
    label: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = false,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = false,
            borderColor = MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.heightIn(min = 48.dp)
    )
}

@Composable
private fun ParameterSliderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = valueText,
                style = MonoMetricStyle.copy(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun VoicePickerSheetContent(
    voices: List<LocalVoiceOption>,
    selectedVoiceId: String?,
    onSelectVoice: (LocalVoiceOption?) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var offlineOnly by remember { mutableStateOf(false) }

    val filtered = remember(voices, query, offlineOnly) {
        voices.filter { voice ->
            val matchOffline = !offlineOnly || voice.isOffline
            val q = query.trim().lowercase()
            val matchQuery = q.isEmpty() ||
                voice.displayName.lowercase().contains(q) ||
                voice.languageLabel.lowercase().contains(q) ||
                voice.localeTag.lowercase().contains(q)
            matchOffline && matchQuery
        }
    }

    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Pilih Suara Lokal (${voices.size})",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val installIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                    runCatching { context.startActivity(installIntent) }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("install_tts_data_button")
            ) {
                Text("Unduh Suara", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val settingsIntent = Intent("com.android.settings.TTS_SETTINGS")
                    runCatching { context.startActivity(settingsIntent) }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("open_tts_settings_button")
            ) {
                Text("Setelan TTS HP", maxLines = 1)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari bahasa atau nama suara…") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null
                )
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = offlineOnly,
                onClick = { offlineOnly = !offlineOnly },
                label = { Text("Offline saja") }
            )
            FilterChip(
                selected = selectedVoiceId == null,
                onClick = { onSelectVoice(null) },
                label = { Text("Bawaan sistem") }
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (voices.isEmpty()) {
                        "Tidak ada daftar suara terpasang dari mesin TTS sistem."
                    } else {
                        "Tidak ada suara yang cocok dengan pencarian."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id }) { voice ->
                    val isSelected = voice.id == selectedVoiceId
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onSelectVoice(voice) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voice.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${voice.languageLabel} • ${voice.localeTag}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (voice.quality >= 400) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "HD",
                                            style = MonoBadgeStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (voice.isOffline) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                ) {
                                    Text(
                                        text = if (voice.isOffline) "OFFLINE" else "NET",
                                        style = MonoBadgeStyle,
                                        color = if (voice.isOffline) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val DefaultServerVoicePresets = listOf(
    "alloy",
    "nova",
    "echo",
    "onyx",
    "shimmer",
    "sage",
    "af_heart",
    "bm_george"
)

@Composable
private fun ServerVoicePickerSheetContent(
    currentVoice: String,
    fetchedVoices: List<String>,
    isFetching: Boolean,
    onFetchVoices: () -> Unit,
    onSelectVoice: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var customVoice by remember(currentVoice) { mutableStateOf(currentVoice) }
    val allVoices = remember(fetchedVoices) {
        if (fetchedVoices.isNotEmpty()) fetchedVoices else DefaultServerVoicePresets
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Karakter Suara Server",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (fetchedVoices.isNotEmpty()) {
                        "${fetchedVoices.size} suara dimuat dari server"
                    } else {
                        "Preset umum OpenAI / Kokoro"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onFetchVoices,
                enabled = !isFetching,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sheet_fetch_voices_button")
            ) {
                if (isFetching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Muat")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = customVoice,
                onValueChange = { customVoice = it },
                label = { Text("Nama / ID suara kustom") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .weight(1f)
                    .testTag("custom_server_voice_input")
            )
            Button(
                onClick = { onSelectVoice(customVoice) },
                enabled = customVoice.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(54.dp)
                    .testTag("apply_server_voice_button")
            ) {
                Text("Pakai")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(allVoices, key = { it }) { voiceId ->
                val isSelected = voiceId.equals(currentVoice, ignoreCase = true)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectVoice(voiceId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = voiceId,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Suara aktif",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        TextButton(
            onClick = onOpenSettings,
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Atur URL / Link Sampel Suara")
        }
    }
}

