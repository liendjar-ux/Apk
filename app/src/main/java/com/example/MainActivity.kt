package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.TtsClipEntity
import com.example.firebase.CloudRepository
import com.example.firebase.isFirebaseInitialized
import com.example.firebase.signOutFromGoogle
import com.example.ui.StudioDestination
import com.example.ui.VoiceStudioViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ServerScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.VoiceStudioTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            VoiceStudioTheme {
                VoiceStudioRoot()
            }
        }
    }
}

@Composable
private fun VoiceStudioRoot() {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val firebaseReady = remember(context) { isFirebaseInitialized(context) }
    var useOfflineMode by remember { mutableStateOf(false) }

    var currentUser by remember(firebaseReady) {
        mutableStateOf<FirebaseUser?>(
            if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose { }
        } else {
            val auth = runCatching { Firebase.auth }.getOrNull()
            if (auth == null) {
                onDispose { }
            } else {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                auth.addAuthStateListener(listener)
                onDispose { auth.removeAuthStateListener(listener) }
            }
        }
    }

    val user = currentUser
    when {
        user != null && firebaseReady -> {
            val uid = user.uid
            val cloudRepository = remember(uid) { CloudRepository(application) }
            val displayName = user.displayName ?: user.email?.substringBefore('@') ?: "Kreator VoiceStudio"
            key(uid) {
                val vm: VoiceStudioViewModel = viewModel(
                    key = uid,
                    factory = VoiceStudioViewModel.factory(application, cloudRepository, displayName)
                )
                VoiceStudioApp(
                    currentUser = user,
                    viewModel = vm,
                    onExitOfflineMode = null
                )
            }
        }
        useOfflineMode -> {
            key("offline_local") {
                val vm: VoiceStudioViewModel = viewModel(
                    key = "offline_local",
                    factory = VoiceStudioViewModel.factory(application, null, "Mode Lokal")
                )
                VoiceStudioApp(
                    currentUser = null,
                    viewModel = vm,
                    onExitOfflineMode = { useOfflineMode = false }
                )
            }
        }
        else -> {
            AuthScreen(
                onAuthSuccess = {
                    currentUser = if (firebaseReady) {
                        runCatching { Firebase.auth.currentUser }.getOrNull()
                    } else {
                        null
                    }
                },
                isFirebaseConfigured = firebaseReady,
                onContinueOffline = if (!firebaseReady) {
                    { useOfflineMode = true }
                } else {
                    null
                }
            )
        }
    }
}

private data class NavItemSpec(
    val destination: StudioDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavItemSpec(
        destination = StudioDestination.STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Rounded.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq,
        testTag = "nav_studio"
    ),
    NavItemSpec(
        destination = StudioDestination.HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic,
        testTag = "nav_history"
    ),
    NavItemSpec(
        destination = StudioDestination.SERVER,
        labelRes = R.string.nav_server,
        selectedIcon = Icons.Rounded.CloudQueue,
        unselectedIcon = Icons.Outlined.CloudQueue,
        testTag = "nav_server"
    )
)

@Composable
fun VoiceStudioApp(
    currentUser: FirebaseUser?,
    viewModel: VoiceStudioViewModel,
    onExitOfflineMode: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ttsInitState by viewModel.ttsInitState.collectAsStateWithLifecycle()
    val voices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    val cloudPresetsState by viewModel.cloudPresetsState.collectAsStateWithLifecycle()
    val cloudClipCount by viewModel.cloudClipCount.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()

    var pendingExportClip by remember { mutableStateOf<TtsClipEntity?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/*")
    ) { targetUri ->
        val clip = pendingExportClip
        pendingExportClip = null
        if (targetUri != null && clip != null) {
            scope.launch {
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        val src = File(clip.filePath)
                        context.contentResolver.openOutputStream(targetUri)?.use { out ->
                            src.inputStream().use { input -> input.copyTo(out) }
                        } ?: error("Tidak bisa membuka tujuan simpan.")
                    }.isSuccess
                }
                snackbarHostState.showSnackbar(
                    if (success) "Audio berhasil diekspor." else "Gagal mengekspor audio."
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun shareClip(clip: TtsClipEntity) {
        val file = File(clip.filePath)
        if (!file.exists()) {
            scope.launch { snackbarHostState.showSnackbar("File audio tidak ditemukan.") }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = clip.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Bagikan audio TTS"))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Gagal membagikan file audio.") }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        navItems.forEach { item ->
                            val selected = state.currentDestination == item.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    NavIconWithBadge(
                                        item = item,
                                        selected = selected,
                                        clipCount = clips.size
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = state.currentDestination == item.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    NavIconWithBadge(
                                        item = item,
                                        selected = selected,
                                        clipCount = clips.size
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (state.currentDestination) {
                        StudioDestination.STUDIO -> {
                            StudioScreen(
                                state = state,
                                ttsInitState = ttsInitState,
                                voices = voices,
                                isPlayingSavedClip = playbackState.isPlaying,
                                activePlaybackPath = playbackState.activeFilePath,
                                recordingState = recordingState,
                                diagnostics = viewModel.deviceDiagnostics,
                                onEngineModeChange = viewModel::setEngineMode,
                                onScriptChange = viewModel::updateScriptText,
                                onRateChange = viewModel::updateSpeechRate,
                                onPitchChange = viewModel::updatePitch,
                                onSelectPreset = viewModel::applyVoicePreset,
                                onDynamicIntonationChange = viewModel::setDynamicIntonation,
                                onResetAudioParams = viewModel::resetAudioParameters,
                                onOpenVoicePicker = { viewModel.setVoicePickerVisible(true) },
                                onDismissVoicePicker = { viewModel.setVoicePickerVisible(false) },
                                onSelectVoice = viewModel::selectVoice,
                                onOpenServerVoicePicker = { viewModel.setServerVoicePickerVisible(true) },
                                onDismissServerVoicePicker = { viewModel.setServerVoicePickerVisible(false) },
                                onSelectServerVoice = viewModel::selectServerVoice,
                                onFetchServerVoices = { viewModel.fetchServerVoices() },
                                onToggleRecordSample = viewModel::toggleSampleRecording,
                                onImportVoiceSample = viewModel::importVoiceSample,
                                onPreviewSavedSample = viewModel::previewSavedSample,
                                onClearSavedSample = viewModel::clearSavedSample,
                                onUpdateSampleTranscript = viewModel::updateSampleTranscript,
                                onOpenGeminiVoicePicker = { viewModel.setGeminiVoicePickerVisible(true) },
                                onDismissGeminiVoicePicker = { viewModel.setGeminiVoicePickerVisible(false) },
                                onSelectGeminiVoice = viewModel::selectGeminiVoice,
                                onSelectGeminiLanguage = viewModel::setGeminiLanguageCode,
                                onSelectExpressionPreset = viewModel::applyExpressionPreset,
                                onStyleInstructionChange = viewModel::updateStyleInstruction,
                                onInsertExpressionTag = viewModel::appendExpressionTag,
                                onMultiSpeakerModeChange = viewModel::setMultiSpeakerMode,
                                onAddSpeaker = viewModel::addSpeaker,
                                onRemoveSpeaker = viewModel::removeSpeaker,
                                onSpeakerNameChange = viewModel::updateSpeakerName,
                                onOpenSpeakerVoicePicker = viewModel::openSpeakerVoicePicker,
                                onInsertSpeakerCue = viewModel::insertSpeakerCue,
                                onLoadSampleDialogue = viewModel::loadSampleDialogue,
                                cloudPresetsState = cloudPresetsState,
                                onOpenCloudPresets = { viewModel.setCloudPresetsSheetVisible(true) },
                                onDismissCloudPresets = { viewModel.setCloudPresetsSheetVisible(false) },
                                onOpenSaveCloudPreset = { viewModel.setSavePresetDialogVisible(true) },
                                onDismissSaveCloudPreset = { viewModel.setSavePresetDialogVisible(false) },
                                onSaveCloudPreset = viewModel::saveCurrentAsCloudPreset,
                                onLoadCloudPreset = viewModel::loadCloudPreset,
                                onDeleteCloudPreset = viewModel::deleteCloudPreset,
                                onRetryInit = viewModel::retryLocalTts,
                                onSpeakOrStop = viewModel::speakOrStop,
                                onSaveAudio = viewModel::saveAudioFile,
                                onOpenServerSettings = { viewModel.navigateTo(StudioDestination.SERVER) }
                            )
                        }
                        StudioDestination.HISTORY -> {
                            HistoryScreen(
                                clips = clips,
                                playbackState = playbackState,
                                onBackToStudio = { viewModel.navigateTo(StudioDestination.STUDIO) },
                                onTogglePlay = viewModel::toggleClipPlayback,
                                onSeek = viewModel::seekPlayback,
                                onShare = ::shareClip,
                                onExport = { clip ->
                                    pendingExportClip = clip
                                    exportLauncher.launch(clip.fileName)
                                },
                                onLoadScript = viewModel::loadClipIntoEditor,
                                onDelete = viewModel::deleteClip
                            )
                        }
                        StudioDestination.SERVER -> {
                            ServerScreen(
                                initialConfig = state.serverConfig,
                                isTesting = state.isTestingConnection,
                                isFetchingVoices = state.isFetchingServerVoices,
                                testResult = state.connectionTestResult,
                                diagnostics = viewModel.deviceDiagnostics,
                                ttsInitState = ttsInitState,
                                voiceCount = voices.size,
                                diskUsageBytes = state.diskUsageBytes,
                                accountDisplayName = currentUser?.displayName ?: currentUser?.email ?: "Mode Lokal (Offline)",
                                accountUid = currentUser?.uid ?: "offline-local",
                                cloudPresetCount = (cloudPresetsState as? com.example.ui.CloudPresetsUiState.Success)?.presets?.size ?: 0,
                                cloudClipCount = cloudClipCount,
                                onSignOut = {
                                    viewModel.stopAllAudio()
                                    if (currentUser != null) {
                                        signOutFromGoogle(credentialManager, scope)
                                    } else {
                                        onExitOfflineMode?.invoke()
                                    }
                                },
                                onBackToStudio = { viewModel.navigateTo(StudioDestination.STUDIO) },
                                onSaveConfig = viewModel::saveServerConfig,
                                onTestConnection = viewModel::testConnection,
                                onFetchVoices = { cfg -> viewModel.fetchServerVoices(cfg) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavIconWithBadge(
    item: NavItemSpec,
    selected: Boolean,
    clipCount: Int
) {
    val icon = if (selected) item.selectedIcon else item.unselectedIcon
    val label = stringResource(item.labelRes)
    if (item.destination == StudioDestination.HISTORY && clipCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ) {
                    Text(if (clipCount > 99) "99+" else "$clipCount")
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
