package com.awazai.tts

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            val context = LocalContext.current
            val profileManager = remember { VoiceProfileManager(context) }
            var isDarkMode by remember { mutableStateOf(profileManager.isDarkMode()) }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDarkMode
                    controller.isAppearanceLightNavigationBars = !isDarkMode
                }
            }

            AwazPremiumTheme(darkTheme = isDarkMode) {
                AwazMainScreen(
                    profileManager = profileManager,
                    isDarkMode = isDarkMode,
                    onToggleDarkMode = { enabled ->
                        isDarkMode = enabled
                        profileManager.setDarkMode(enabled)
                    }
                )
            }
        }
    }
}

private enum class AppTab(val title: String) {
    NEURAL("Neural Voices"),
    CLONE("Voice Clone"),
    HISTORY("Library")
}

@Composable
fun AwazMainScreen(
    profileManager: VoiceProfileManager,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AwazTheme.colors

    val ttsEngine = remember { EdgeTtsEngine(context) }
    val cloneEngine = remember { VoiceCloneEngine() }
    val player = remember { AudioPlayerManager(context) }
    val recorder = remember { WavAudioRecorder() }

    val playbackState by player.state.collectAsState()

    var activeTab by remember { mutableStateOf(AppTab.NEURAL) }
    var showMenuDrawer by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var engineMode by remember { mutableStateOf(profileManager.getEngineMode()) }
    var apiCreds by remember { mutableStateOf(profileManager.getApiCredentials()) }

    var selectedLang by remember { mutableStateOf(VoiceCatalog.languages.first()) }
    var availableVoices by remember(selectedLang) {
        mutableStateOf(VoiceCatalog.voicesForLanguage(selectedLang.code))
    }
    var selectedVoice by remember(selectedLang) {
        mutableStateOf(availableVoices.first())
    }
    var ttsText by remember { mutableStateOf(selectedLang.sampleText) }
    var speedPercent by remember { mutableFloatStateOf(0f) }
    var pitchHz by remember { mutableFloatStateOf(0f) }
    var isGeneratingTts by remember { mutableStateOf(false) }

    var showLangSheet by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var showCloneModelSheet by remember { mutableStateOf(false) }
    var showCloneLangSheet by remember { mutableStateOf(false) }

    // Default to Free HF Chatterbox so zero Colab setup is required out of the box!
    var cloneBackend by remember { mutableStateOf(CloneBackend.HF_CHATTERBOX) }
    var colabUrl by remember { mutableStateOf(profileManager.getColabUrl()) }
    var cloneLang by remember { mutableStateOf(VoiceCatalog.languages.first()) }
    var cloneText by remember { mutableStateOf(cloneLang.sampleText) }
    var sampleTranscript by remember { mutableStateOf("") }
    var expressiveness by remember { mutableFloatStateOf(0.55f) }
    var voiceSimilarity by remember { mutableFloatStateOf(0.75f) }
    var profiles by remember { mutableStateOf(profileManager.getProfiles()) }
    var selectedProfile by remember { mutableStateOf(profiles.firstOrNull()) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var micAmplitude by remember { mutableFloatStateOf(0f) }
    var isCloning by remember { mutableStateOf(false) }
    var pendingRecordFile by remember { mutableStateOf<File?>(null) }

    var historyItems by remember { mutableStateOf(profileManager.getHistory()) }
    var statusMessage by remember { mutableStateOf("Ready • Full-Script Audio Merger & Human AI Voices") }
    var isErrorStatus by remember { mutableStateOf(false) }

    BackHandler(enabled = showMenuDrawer) {
        showMenuDrawer = false
    }

    LaunchedEffect(playbackState.isPlaying) {
        while (playbackState.isPlaying) {
            player.refreshProgress()
            delay(250)
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSeconds = 0
            while (isRecording) {
                delay(1000)
                recordingSeconds++
                if (recordingSeconds >= 25) {
                    recorder.stopRecording()
                    isRecording = false
                    pendingRecordFile?.let { file ->
                        val prof = VoiceProfile(
                            id = UUID.randomUUID().toString(),
                            name = "My Voice #${profiles.size + 1} (${recordingSeconds}s)",
                            filePath = file.absolutePath
                        )
                        profileManager.addProfile(prof)
                        profiles = profileManager.getProfiles()
                        selectedProfile = prof
                        statusMessage = "Voice sample save ho gaya (${recordingSeconds}s)!"
                        isErrorStatus = false
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder.stopRecording()
            player.stop()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val outFile = File(profileManager.profilesDir, "rec_${System.currentTimeMillis()}.wav")
            pendingRecordFile = outFile
            isRecording = true
            statusMessage = "Recording chal rahi hai... 8–15 second saaf bolein."
            isErrorStatus = false
            recorder.startRecording(
                outputFile = outFile,
                onAmplitude = { amp -> micAmplitude = amp },
                onError = { err ->
                    isRecording = false
                    statusMessage = err
                    isErrorStatus = true
                }
            )
        } else {
            Toast.makeText(context, "Voice record karne ke liye Mic permission zaroori hai.", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val origName = queryFileName(context, uri) ?: "sample_${System.currentTimeMillis()}.wav"
                    val ext = origName.substringAfterLast('.', "wav").lowercase()
                    val destFile = File(profileManager.profilesDir, "import_${System.currentTimeMillis()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    }
                    val prof = VoiceProfile(
                        id = UUID.randomUUID().toString(),
                        name = origName.substringBeforeLast('.').take(24),
                        filePath = destFile.absolutePath
                    )
                    profileManager.addProfile(prof)
                    withContext(Dispatchers.Main) {
                        profiles = profileManager.getProfiles()
                        selectedProfile = prof
                        statusMessage = "Audio sample load ho gaya: ${prof.name}"
                        isErrorStatus = false
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        statusMessage = "Audio import error: ${e.message}"
                        isErrorStatus = true
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.background,
            bottomBar = {
                AnimatedVisibility(
                    visible = playbackState.currentFile != null,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = fadeOut()
                ) {
                    FloatingAudioPlayerBar(
                        state = playbackState,
                        onTogglePlay = { player.togglePlayPause() },
                        onSeek = { player.seekTo(it) },
                        onSave = {
                            playbackState.currentFile?.let { file ->
                                try {
                                    val savedPath = player.saveToDeviceMusic(file, playbackState.title)
                                    Toast.makeText(context, "Saved: $savedPath", Toast.LENGTH_LONG).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Save fail: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onShare = {
                            playbackState.currentFile?.let { file ->
                                try {
                                    player.shareAudio(file)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Share error: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
                    .statusBarsPadding()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AppTopHeader(
                    onMenuClick = { showMenuDrawer = true }
                )

                SegmentedAppTabs(
                    activeTab = activeTab,
                    onTabSelected = { activeTab = it }
                )

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "app_tab_content"
                ) { tab ->
                    when (tab) {
                        AppTab.NEURAL -> {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                CleanCard {
                                    AnimatedSelectorTrigger(
                                        label = "Language",
                                        valueTitle = selectedLang.name,
                                        valueSubtitle = selectedLang.nativeName,
                                        icon = Icons.Rounded.Language,
                                        badgeText = "${availableVoices.size} VOICES",
                                        isExpanded = showLangSheet,
                                        onClick = { showLangSheet = true }
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    AnimatedSelectorTrigger(
                                        label = "Voice Model",
                                        valueTitle = selectedVoice.displayName,
                                        valueSubtitle = "${selectedVoice.gender.label} • ${selectedVoice.style}",
                                        icon = Icons.Rounded.RecordVoiceOver,
                                        badgeText = if (selectedVoice.isMultilingual) "PRO HD" else selectedVoice.gender.label.uppercase(),
                                        isExpanded = showVoiceSheet,
                                        onClick = { showVoiceSheet = true }
                                    )
                                }

                                CleanCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "SCRIPT / TEXT",
                                                color = colors.textSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.9.sp
                                            )
                                            CleanBadge("FULL SCRIPT", colors.emerald)
                                        }
                                        if (ttsText.isNotEmpty()) {
                                            Text(
                                                text = "Clear",
                                                color = colors.accentPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.clickable { ttsText = "" }
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    OutlinedTextField(
                                        value = ttsText,
                                        onValueChange = { ttsText = it },
                                        placeholder = {
                                            Text(
                                                "Yahan jitna chahe lamba text likhein ya paste karein — poori script ek saath merge hogi...",
                                                color = colors.textMuted
                                            )
                                        },
                                        minLines = 4,
                                        maxLines = 10,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = colors.accentPrimary,
                                            unfocusedBorderColor = colors.borderLight,
                                            focusedContainerColor = colors.canvasLight,
                                            unfocusedContainerColor = colors.canvasLight,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    val chunksCount = if (ttsText.isBlank()) 0 else ttsEngine.splitIntoChunks(ttsText.trim(), 580).size
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${ttsText.length} characters",
                                            color = colors.textMuted,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = if (chunksCount > 1) "Clean WAV Merge: $chunksCount parts" else "Engine: ${engineMode.badge}",
                                            color = colors.accentPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                CleanCard {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Tune, null, tint = colors.accentPrimary, modifier = Modifier.size(18.dp))
                                        Text(
                                            "VOICE TUNING",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.9.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    TuningSliderRow(
                                        label = "Speed",
                                        valueText = "${if (speedPercent >= 0) "+" else ""}${speedPercent.roundToInt()}%",
                                        value = speedPercent,
                                        range = -40f..60f,
                                        onValueChange = { speedPercent = it }
                                    )

                                    TuningSliderRow(
                                        label = "Pitch (Deep / Soft)",
                                        valueText = "${if (pitchHz >= 0) "+" else ""}${pitchHz.roundToInt()} Hz",
                                        value = pitchHz,
                                        range = -20f..20f,
                                        onValueChange = { pitchHz = it }
                                    )
                                }

                                PrimaryActionButton(
                                    text = if (isGeneratingTts) "Generating Full Audio..." else "Generate & Play",
                                    loading = isGeneratingTts,
                                    leadingIcon = {
                                        if (isGeneratingTts) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.5.dp,
                                                color = colors.accentPrimary
                                            )
                                        } else {
                                            Icon(Icons.Rounded.GraphicEq, null, tint = colors.onAccent)
                                        }
                                    },
                                    onClick = {
                                        if (ttsText.isBlank()) {
                                            statusMessage = "Pehle kuch text likhein!"
                                            isErrorStatus = true
                                            return@PrimaryActionButton
                                        }
                                        isGeneratingTts = true
                                        isErrorStatus = false
                                        statusMessage = "Poori script ki voice generate ho rahi hai..."
                                        scope.launch {
                                            try {
                                                val result = ttsEngine.synthesizeUnlimited(
                                                    text = ttsText,
                                                    language = selectedLang,
                                                    voice = selectedVoice,
                                                    ratePercent = speedPercent.roundToInt(),
                                                    pitchHz = pitchHz.roundToInt(),
                                                    engineMode = engineMode,
                                                    apiCreds = apiCreds,
                                                    colabUrl = colabUrl,
                                                    outputDir = profileManager.historyDir,
                                                    onProgress = { msg ->
                                                        scope.launch(Dispatchers.Main) {
                                                            statusMessage = msg
                                                        }
                                                    }
                                                )
                                                val item = GeneratedAudioItem(
                                                    id = UUID.randomUUID().toString(),
                                                    title = ttsText.trim().take(42),
                                                    voiceLabel = "${selectedVoice.displayName} • ${result.engineUsed}",
                                                    filePath = result.file.absolutePath,
                                                    isClone = false
                                                )
                                                profileManager.addHistory(item)
                                                historyItems = profileManager.getHistory()
                                                player.playFile(result.file, item.title, item.voiceLabel)
                                                val partsInfo = if (result.partsCount > 1) " (${result.partsCount} parts merged)" else ""
                                                statusMessage = "Ready: ${result.engineUsed}$partsInfo • Niche se Save ya Share karein."
                                                isErrorStatus = false
                                            } catch (e: Exception) {
                                                statusMessage = e.message ?: "Audio generate nahi hua. Dobara try karein."
                                                isErrorStatus = true
                                            } finally {
                                                isGeneratingTts = false
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        AppTab.CLONE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                CleanCard(highlightAccent = true) {
                                    AnimatedSelectorTrigger(
                                        label = "Clone AI Model",
                                        valueTitle = cloneBackend.title,
                                        valueSubtitle = cloneBackend.subtitle,
                                        icon = Icons.Rounded.Memory,
                                        badgeText = cloneBackend.badge,
                                        isExpanded = showCloneModelSheet,
                                        onClick = { showCloneModelSheet = true }
                                    )

                                    AnimatedVisibility(
                                        visible = cloneBackend == CloneBackend.COLAB_ULTRA,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column(modifier = Modifier.padding(top = 14.dp)) {
                                            Text(
                                                "COLAB CLOUDFLARE URL (OPTIONAL)",
                                                color = colors.accentPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.7.sp
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            OutlinedTextField(
                                                value = colabUrl,
                                                onValueChange = {
                                                    colabUrl = it
                                                    profileManager.saveColabUrl(it)
                                                },
                                                placeholder = {
                                                    Text("https://xxxx.trycloudflare.com", color = colors.textMuted, fontSize = 13.sp)
                                                },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = colors.accentPrimary,
                                                    unfocusedBorderColor = colors.borderLight,
                                                    focusedContainerColor = colors.canvasLight,
                                                    unfocusedContainerColor = colors.canvasLight,
                                                    focusedTextColor = colors.textPrimary,
                                                    unfocusedTextColor = colors.textPrimary
                                                ),
                                                trailingIcon = {
                                                    IconButton(onClick = {
                                                        scope.launch {
                                                            try {
                                                                statusMessage = "Colab server check ho raha hai..."
                                                                isErrorStatus = false
                                                                val ok = cloneEngine.testColabServer(colabUrl)
                                                                statusMessage = ok
                                                                Toast.makeText(context, ok, Toast.LENGTH_SHORT).show()
                                                            } catch (e: Exception) {
                                                                statusMessage = "Colab test fail: ${e.message}"
                                                                isErrorStatus = true
                                                            }
                                                        }
                                                    }) {
                                                        Icon(Icons.Rounded.CloudDone, "Test", tint = colors.emerald)
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    AnimatedSelectorTrigger(
                                        label = "Target Language",
                                        valueTitle = cloneLang.name,
                                        valueSubtitle = cloneLang.nativeName,
                                        icon = Icons.Rounded.Language,
                                        isExpanded = showCloneLangSheet,
                                        onClick = { showCloneLangSheet = true }
                                    )
                                }

                                CleanCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "REFERENCE VOICE (8–15 SEC CLEAR AUDIO)",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.8.sp
                                        )
                                        if (isRecording) {
                                            CleanBadge("REC ${recordingSeconds}s", colors.roseError)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            onClick = {
                                                if (isRecording) {
                                                    recorder.stopRecording()
                                                    isRecording = false
                                                    pendingRecordFile?.let { file ->
                                                        if (file.exists() && file.length() > 4000) {
                                                            val prof = VoiceProfile(
                                                                id = UUID.randomUUID().toString(),
                                                                name = "My Voice #${profiles.size + 1} (${recordingSeconds}s)",
                                                                filePath = file.absolutePath
                                                            )
                                                            profileManager.addProfile(prof)
                                                            profiles = profileManager.getProfiles()
                                                            selectedProfile = prof
                                                            statusMessage = "Voice sample save ho gaya (${recordingSeconds}s)!"
                                                            isErrorStatus = false
                                                        }
                                                    }
                                                } else {
                                                    val hasPerm = ContextCompat.checkSelfPermission(
                                                        context,
                                                        Manifest.permission.RECORD_AUDIO
                                                    ) == PackageManager.PERMISSION_GRANTED
                                                    if (hasPerm) {
                                                        val outFile = File(
                                                            profileManager.profilesDir,
                                                            "rec_${System.currentTimeMillis()}.wav"
                                                        )
                                                        pendingRecordFile = outFile
                                                        isRecording = true
                                                        statusMessage = "Shant jagah par 8–15 second saaf bolein..."
                                                        isErrorStatus = false
                                                        recorder.startRecording(
                                                            outputFile = outFile,
                                                            onAmplitude = { micAmplitude = it },
                                                            onError = { err ->
                                                                isRecording = false
                                                                statusMessage = err
                                                                isErrorStatus = true
                                                            }
                                                        )
                                                    } else {
                                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isRecording) colors.roseSoft else colors.accentSoft,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isRecording) colors.roseError else colors.accentBorder
                                            )
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                                    contentDescription = null,
                                                    tint = if (isRecording) colors.roseError else colors.accentPrimary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (isRecording) "Stop (${recordingSeconds}s)" else "Record Mic",
                                                    color = if (isRecording) colors.roseError else colors.accentPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }

                                        Surface(
                                            onClick = { audioPickerLauncher.launch("audio/*") },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            color = colors.canvasLight,
                                            border = BorderStroke(1.dp, colors.borderLight)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.FolderOpen,
                                                    null,
                                                    tint = colors.textPrimary,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    "Upload Audio",
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(visible = isRecording) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 12.dp)
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.surfaceMuted)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(micAmplitude.coerceIn(0.05f, 1f))
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(colors.primaryGradient)
                                            )
                                        }
                                    }

                                    if (profiles.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            profiles.take(4).forEach { prof ->
                                                val isSel = selectedProfile?.id == prof.id
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(
                                                            if (isSel) colors.accentSoft
                                                            else colors.canvasLight
                                                        )
                                                        .border(
                                                            1.dp,
                                                            if (isSel) colors.accentPrimary else colors.borderLight,
                                                            RoundedCornerShape(14.dp)
                                                        )
                                                        .clickable { selectedProfile = prof }
                                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        if (isSel) Icons.Rounded.CheckCircle else Icons.Rounded.Mic,
                                                        null,
                                                        tint = if (isSel) colors.accentPrimary else colors.textMuted,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(
                                                        prof.name,
                                                        color = colors.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            player.playFile(File(prof.filePath), prof.name, "Reference Voice")
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.PlayArrow, "Preview", tint = colors.accentPrimary, modifier = Modifier.size(18.dp))
                                                    }
                                                    IconButton(
                                                        onClick = {
                                                            profileManager.deleteProfile(prof.id)
                                                            profiles = profileManager.getProfiles()
                                                            if (selectedProfile?.id == prof.id) {
                                                                selectedProfile = profiles.firstOrNull()
                                                            }
                                                        },
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Delete, "Delete", tint = colors.textMuted, modifier = Modifier.size(17.dp))
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            "Tip: Shant kamre mein 8–15 second clear awaaz record ya upload karein — jitna saaf sample hoga, utna hi realistic clone banega.",
                                            color = colors.textMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                CleanCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "CLONED AWAAZ KA TEXT",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.9.sp
                                        )
                                        CleanBadge("FULL SCRIPT", colors.emerald)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = cloneText,
                                        onValueChange = { cloneText = it },
                                        placeholder = { Text("Cloned awaaz mein kya bulwana hai?", color = colors.textMuted) },
                                        minLines = 3,
                                        maxLines = 9,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = colors.accentPrimary,
                                            unfocusedBorderColor = colors.borderLight,
                                            focusedContainerColor = colors.canvasLight,
                                            unfocusedContainerColor = colors.canvasLight,
                                            focusedTextColor = colors.textPrimary,
                                            unfocusedTextColor = colors.textPrimary
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    AnimatedVisibility(visible = cloneBackend == CloneBackend.HF_INDICF5) {
                                        OutlinedTextField(
                                            value = sampleTranscript,
                                            onValueChange = { sampleTranscript = it },
                                            placeholder = {
                                                Text("Reference audio mein kya bola gaya hai (IndicF5 ke liye)", color = colors.textMuted, fontSize = 13.sp)
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = colors.accentPrimary,
                                                unfocusedBorderColor = colors.borderLight,
                                                focusedContainerColor = colors.canvasLight,
                                                unfocusedContainerColor = colors.canvasLight,
                                                focusedTextColor = colors.textPrimary,
                                                unfocusedTextColor = colors.textPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 10.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    TuningSliderRow(
                                        label = "Exact Voice Match (Similarity)",
                                        valueText = "${(voiceSimilarity * 100).roundToInt()}%",
                                        value = voiceSimilarity,
                                        range = 0.1f..1.0f,
                                        onValueChange = { voiceSimilarity = it }
                                    )

                                    TuningSliderRow(
                                        label = "Emotion / Expressiveness",
                                        valueText = "${(expressiveness * 100).roundToInt()}%",
                                        value = expressiveness,
                                        range = 0.1f..1.0f,
                                        onValueChange = { expressiveness = it }
                                    )
                                }

                                PrimaryActionButton(
                                    text = if (isCloning) "Cloning Full Script..." else "Clone & Play Voice",
                                    loading = isCloning,
                                    leadingIcon = {
                                        if (isCloning) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                strokeWidth = 2.5.dp,
                                                color = colors.accentPrimary
                                            )
                                        } else {
                                            Icon(Icons.Rounded.AutoAwesome, null, tint = colors.onAccent)
                                        }
                                    },
                                    onClick = {
                                        val refProf = selectedProfile
                                        if (refProf == null) {
                                            statusMessage = "Pehle apni awaaz record ya upload karein!"
                                            isErrorStatus = true
                                            return@PrimaryActionButton
                                        }
                                        isCloning = true
                                        isErrorStatus = false
                                        statusMessage = "Voice cloning shuru ho rahi hai..."
                                        scope.launch {
                                            try {
                                                val outFile = File(
                                                    profileManager.historyDir,
                                                    "clone_${System.currentTimeMillis()}.wav"
                                                )
                                                cloneEngine.cloneVoice(
                                                    backend = cloneBackend,
                                                    customUrl = if (cloneBackend == CloneBackend.COLAB_ULTRA) colabUrl else "",
                                                    hfToken = apiCreds.hfToken,
                                                    referenceAudio = File(refProf.filePath),
                                                    text = cloneText,
                                                    languageCode = cloneLang.cloneLangCode,
                                                    sampleTranscript = sampleTranscript,
                                                    expressiveness = expressiveness,
                                                    voiceSimilarity = voiceSimilarity,
                                                    outputFile = outFile,
                                                    onProgress = { msg ->
                                                        scope.launch(Dispatchers.Main) {
                                                            statusMessage = msg
                                                        }
                                                    }
                                                )
                                                val item = GeneratedAudioItem(
                                                    id = UUID.randomUUID().toString(),
                                                    title = cloneText.trim().take(42),
                                                    voiceLabel = "Clone • ${refProf.name}",
                                                    filePath = outFile.absolutePath,
                                                    isClone = true
                                                )
                                                profileManager.addHistory(item)
                                                historyItems = profileManager.getHistory()
                                                player.playFile(outFile, item.title, item.voiceLabel)
                                                statusMessage = "Poori cloned voice ready! Niche se Save ya Share karein."
                                                isErrorStatus = false
                                            } catch (e: Exception) {
                                                statusMessage = e.message ?: "Voice cloning fail ho gayi."
                                                isErrorStatus = true
                                            } finally {
                                                isCloning = false
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        AppTab.HISTORY -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (historyItems.isEmpty()) {
                                    CleanCard {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                Icons.Rounded.History,
                                                null,
                                                tint = colors.accentPrimary.copy(alpha = 0.55f),
                                                modifier = Modifier.size(44.dp)
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text("Abhi koi saved audio nahi hai", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "Jo bhi voice aap generate karenge wo yahan automatically save ho jayegi.",
                                                color = colors.textSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                } else {
                                    historyItems.forEach { item ->
                                        val isCurrent = playbackState.currentFile?.absolutePath == item.filePath
                                        CleanCard(highlightAccent = isCurrent, cornerRadius = 18.dp) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isCurrent) colors.accentPrimary else colors.accentSoft
                                                        )
                                                        .clickable {
                                                            if (isCurrent) {
                                                                player.togglePlayPause()
                                                            } else {
                                                                player.playFile(File(item.filePath), item.title, item.voiceLabel)
                                                            }
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = if (isCurrent && playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                        contentDescription = "Play",
                                                        tint = if (isCurrent) colors.onAccent else colors.accentPrimary
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            item.title,
                                                            color = colors.textPrimary,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        if (item.isClone) {
                                                            CleanBadge("CLONE", colors.emerald)
                                                        }
                                                    }
                                                    Text(item.voiceLabel, color = colors.textSecondary, fontSize = 12.sp)
                                                }
                                                IconButton(onClick = {
                                                    try {
                                                        val saved = player.saveToDeviceMusic(File(item.filePath), item.title)
                                                        Toast.makeText(context, "Saved: $saved", Toast.LENGTH_SHORT).show()
                                                    } catch (e: Exception) {
                                                        Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                                    }
                                                }) {
                                                    Icon(Icons.Rounded.Download, "Save", tint = colors.accentPrimary, modifier = Modifier.size(20.dp))
                                                }
                                                IconButton(onClick = {
                                                    profileManager.deleteHistoryItem(item.id)
                                                    historyItems = profileManager.getHistory()
                                                }) {
                                                    Icon(Icons.Rounded.Delete, "Delete", tint = colors.textMuted, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                StatusConsoleCard(message = statusMessage, isError = isErrorStatus)

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        AnimatedMenuDrawerOverlay(
            visible = showMenuDrawer,
            isDarkMode = isDarkMode,
            savedCount = historyItems.size,
            activeApisCount = apiCreds.activeCount,
            onToggleDarkMode = onToggleDarkMode,
            onOpenSettings = { showSettingsSheet = true },
            onDismiss = { showMenuDrawer = false }
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            selectedEngineMode = engineMode,
            apiCredentials = apiCreds,
            historyCount = historyItems.size,
            onSelectEngineMode = { mode ->
                engineMode = mode
                profileManager.setEngineMode(mode)
                statusMessage = "Engine updated: ${mode.title}"
                isErrorStatus = false
            },
            onSaveApiCredentials = { newCreds ->
                apiCreds = newCreds
                profileManager.saveApiCredentials(newCreds)
                Toast.makeText(context, "API Keys save ho gayi!", Toast.LENGTH_SHORT).show()
                statusMessage = "Settings saved (${newCreds.activeCount} active API key/token)."
                isErrorStatus = false
            },
            onResetTuning = {
                speedPercent = 0f
                pitchHz = 0f
                voiceSimilarity = 0.75f
                expressiveness = 0.55f
                Toast.makeText(context, "Speed, Pitch & Clone sliders reset ho gaye.", Toast.LENGTH_SHORT).show()
            },
            onClearHistory = {
                player.stop()
                profileManager.clearAllHistory()
                historyItems = emptyList()
                Toast.makeText(context, "Saved audio library clear ho gayi.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showLangSheet) {
        LanguageSelectorSheet(
            languages = VoiceCatalog.languages,
            selected = selectedLang,
            onSelect = { newLang ->
                selectedLang = newLang
                val newList = VoiceCatalog.voicesForLanguage(newLang.code)
                availableVoices = newList
                selectedVoice = newList.first()
                if (ttsText.isBlank() || VoiceCatalog.languages.any { it.sampleText == ttsText }) {
                    ttsText = newLang.sampleText
                }
            },
            onDismiss = { showLangSheet = false }
        )
    }

    if (showVoiceSheet) {
        VoiceSelectorSheet(
            voices = availableVoices,
            selected = selectedVoice,
            languageName = selectedLang.name,
            onSelect = { selectedVoice = it },
            onDismiss = { showVoiceSheet = false }
        )
    }

    if (showCloneModelSheet) {
        CloneModelSelectorSheet(
            selected = cloneBackend,
            onSelect = { cloneBackend = it },
            onDismiss = { showCloneModelSheet = false }
        )
    }

    if (showCloneLangSheet) {
        LanguageSelectorSheet(
            languages = VoiceCatalog.languages,
            selected = cloneLang,
            onSelect = { newLang ->
                cloneLang = newLang
                if (cloneText.isBlank() || VoiceCatalog.languages.any { it.sampleText == cloneText }) {
                    cloneText = newLang.sampleText
                }
            },
            onDismiss = { showCloneLangSheet = false }
        )
    }
}

@Composable
private fun AppTopHeader(
    onMenuClick: () -> Unit
) {
    val colors = AwazTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = if (colors.isDark) 0.dp else 3.dp,
                color = Color.Transparent
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.brandIconGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column {
                Text(
                    text = "AwazAI",
                    color = colors.textPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "Human AI Voice & Cloning",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
            }
        }

        Surface(
            onClick = onMenuClick,
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(14.dp),
            color = colors.canvasLight,
            border = BorderStroke(1.dp, colors.borderLight)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open Menu",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun SegmentedAppTabs(
    activeTab: AppTab,
    onTabSelected: (AppTab) -> Unit
) {
    val colors = AwazTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceMuted)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AppTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val txt by animateColorAsState(
                if (selected) colors.accentPrimary else colors.textSecondary,
                animationSpec = tween(200),
                label = "tab_txt"
            )
            Surface(
                onClick = { onTabSelected(tab) },
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) colors.cardSurface else Color.Transparent,
                shadowElevation = if (selected && !colors.isDark) 2.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = tab.title,
                        color = txt,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun TuningSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val colors = AwazTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            CleanBadge(valueText)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colors.accentPrimary,
                activeTrackColor = colors.accentPrimary,
                inactiveTrackColor = colors.borderLight
            )
        )
    }
}

@Composable
private fun StatusConsoleCard(message: String, isError: Boolean) {
    val colors = AwazTheme.colors
    val accent = if (isError) colors.roseError else colors.emerald
    val bg = if (isError) colors.roseSoft else colors.emeraldSoft
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = message,
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun FloatingAudioPlayerBar(
    state: PlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val colors = AwazTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.cardSurface,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, colors.borderLight)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.primaryGradient)
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = colors.onAccent,
                        modifier = Modifier.size(25.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title.ifBlank { "Generated Audio" },
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.subtitle,
                        color = colors.accentPrimary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedWaveBars(isPlaying = state.isPlaying)

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(onClick = onSave) {
                    Icon(Icons.Rounded.Download, "Save to Phone", tint = colors.accentPrimary)
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Rounded.Share, "Share", tint = colors.textSecondary)
                }
            }

            val dur = state.durationMs.coerceAtLeast(1)
            val pos = state.positionMs.coerceIn(0, dur)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(formatTime(pos), color = colors.textMuted, fontSize = 10.sp)
                Slider(
                    value = pos.toFloat(),
                    onValueChange = { onSeek(it.roundToInt()) },
                    valueRange = 0f..dur.toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .height(28.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accentPrimary,
                        activeTrackColor = colors.accentPrimary,
                        inactiveTrackColor = colors.borderLight
                    )
                )
                Text(formatTime(dur), color = colors.textMuted, fontSize = 10.sp)
            }
        }
    }
}

private fun formatTime(ms: Int): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%02d:%02d".format(min, sec)
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIdx >= 0 && cursor.moveToFirst()) {
            return cursor.getString(nameIdx)
        }
    }
    return null
}
