package com.awazai.tts

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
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
                AwazCloneApp(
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

private enum class CloneTab(val title: String) {
    CLONE("Clone"),
    MY_VOICES("My Voices"),
    LIBRARY("Library")
}

@Composable
fun AwazCloneApp(
    profileManager: VoiceProfileManager,
    isDarkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AwazTheme.colors

    val cloneEngine = remember { VoiceCloneEngine() }
    val player = remember { AudioPlayerManager(context) }
    val recorder = remember { WavAudioRecorder() }

    val playbackState by player.state.collectAsState()

    var activeTab by remember { mutableStateOf(CloneTab.CLONE) }
    var showMenuDrawer by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showVoicePickerSheet by remember { mutableStateOf(false) }
    var showLangSheet by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<VoiceProfile?>(null) }

    var cloneBackend by remember { mutableStateOf(profileManager.getCloneBackend()) }
    var hfToken by remember { mutableStateOf(profileManager.getHfToken()) }
    var colabUrl by remember { mutableStateOf(profileManager.getColabUrl()) }
    var colabStatusText by remember { mutableStateOf("") }
    var isTestingColab by remember { mutableStateOf(false) }
    var makhrajGuard by remember { mutableStateOf(profileManager.isMakhrajGuardEnabled()) }

    var profiles by remember { mutableStateOf(profileManager.getProfiles()) }
    var selectedProfile by remember {
        val lastId = profileManager.getSelectedProfileId()
        mutableStateOf(profiles.firstOrNull { it.id == lastId } ?: profiles.firstOrNull())
    }

    var selectedLang by remember { mutableStateOf(VoiceCatalog.languages.first()) }
    var scriptText by remember { mutableStateOf(selectedLang.sampleText) }

    var activePreset by remember { mutableStateOf(ClonePreset.EXACT_MATCH) }
    var voiceSimilarity by remember { mutableFloatStateOf(ClonePreset.EXACT_MATCH.similarity) }
    var expressiveness by remember { mutableFloatStateOf(ClonePreset.EXACT_MATCH.expressiveness) }
    var makhrajCrispness by remember { mutableFloatStateOf(ClonePreset.EXACT_MATCH.makhrajCrispness) }

    // Recording & importing state (unlimited saved voices!)
    var newVoiceNameDraft by remember { mutableStateOf("") }
    var newVoiceTagDraft by remember { mutableStateOf(VoiceCatalog.voiceTags.first()) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var micAmplitude by remember { mutableFloatStateOf(0f) }
    var pendingRecordFile by remember { mutableStateOf<File?>(null) }
    var isProcessingSample by remember { mutableStateOf(false) }

    var isCloning by remember { mutableStateOf(false) }
    var historyItems by remember { mutableStateOf(profileManager.getHistory()) }
    var statusMessage by remember { mutableStateOf("Ready • Apni awaaz ek baar save karein aur unlimited clone karein") }
    var isErrorStatus by remember { mutableStateOf(false) }

    BackHandler(enabled = showMenuDrawer) {
        showMenuDrawer = false
    }

    fun selectVoiceProfile(profile: VoiceProfile) {
        selectedProfile = profile
        profileManager.setSelectedProfileId(profile.id)
    }

    fun finalizeSavedVoice(rawFile: File, fallbackName: String) {
        isProcessingSample = true
        statusMessage = "Voice sample clean aur 24kHz HD mein optimize ho raha hai..."
        isErrorStatus = false
        scope.launch(Dispatchers.IO) {
            try {
                val cleanFile = File(profileManager.profilesDir, "voice_${System.currentTimeMillis()}.wav")
                val info = AudioStitcher.preprocessReferenceAudio(rawFile, cleanFile, maxDurationSec = 18)
                if (rawFile.absolutePath != cleanFile.absolutePath) {
                    rawFile.delete()
                }
                val finalName = newVoiceNameDraft.trim().ifBlank { fallbackName }
                val prof = VoiceProfile(
                    id = UUID.randomUUID().toString(),
                    name = finalName,
                    tag = newVoiceTagDraft,
                    filePath = info.file.absolutePath,
                    durationSec = info.durationSec,
                    isCleanedHd = info.cleaned
                )
                profileManager.addOrUpdateProfile(prof)
                withContext(Dispatchers.Main) {
                    profiles = profileManager.getProfiles()
                    selectVoiceProfile(prof)
                    newVoiceNameDraft = ""
                    isProcessingSample = false
                    statusMessage = "Voice save ho gayi: ${prof.name} (${prof.durationSec}s Clean HD)! Ab jab chahein select karke clone karein."
                    isErrorStatus = false
                    Toast.makeText(context, "Saved: ${prof.name}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isProcessingSample = false
                    statusMessage = "Voice save error: ${e.message}"
                    isErrorStatus = true
                }
            }
        }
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
                if (recordingSeconds >= 20) {
                    recorder.stopRecording()
                    isRecording = false
                    pendingRecordFile?.let { file ->
                        finalizeSavedVoice(file, "My Voice #${profiles.size + 1}")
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
            val outFile = File(profileManager.profilesDir, "raw_rec_${System.currentTimeMillis()}.wav")
            pendingRecordFile = outFile
            isRecording = true
            statusMessage = "Recording ON: Shant jagah mein 10–15 second saaf aur aaram se bolein..."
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
            isProcessingSample = true
            statusMessage = "Audio import aur noise/silence clean ho rahi hai..."
            isErrorStatus = false
            scope.launch(Dispatchers.IO) {
                try {
                    val origName = queryFileName(context, uri) ?: "Voice_${profiles.size + 1}.wav"
                    val ext = origName.substringAfterLast('.', "wav").lowercase()
                    val tempRaw = File(context.cacheDir, "import_raw_${System.currentTimeMillis()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempRaw).use { output -> input.copyTo(output) }
                    }
                    val niceBase = origName.substringBeforeLast('.').take(26).ifBlank { "Voice #${profiles.size + 1}" }
                    withContext(Dispatchers.Main) {
                        finalizeSavedVoice(tempRaw, niceBase)
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        isProcessingSample = false
                        statusMessage = "Audio import error: ${e.message}"
                        isErrorStatus = true
                    }
                }
            }
        }
    }

    fun startOrStopRecording() {
        if (isRecording) {
            recorder.stopRecording()
            isRecording = false
            pendingRecordFile?.let { file ->
                if (file.exists() && file.length() > 4000) {
                    finalizeSavedVoice(file, "My Voice #${profiles.size + 1}")
                } else {
                    statusMessage = "Recording bahut chhoti thi — kam se kam 6 second bolein."
                    isErrorStatus = true
                }
            }
        } else {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                val outFile = File(profileManager.profilesDir, "raw_rec_${System.currentTimeMillis()}.wav")
                pendingRecordFile = outFile
                isRecording = true
                statusMessage = "Recording ON: Shant jagah mein 10–15 second saaf aur aaram se bolein..."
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
                    voicesCount = profiles.size,
                    onMenuClick = { showMenuDrawer = true }
                )

                SegmentedCloneTabs(
                    activeTab = activeTab,
                    voicesCount = profiles.size,
                    libraryCount = historyItems.size,
                    onTabSelected = { activeTab = it }
                )

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "clone_tab_content"
                ) { tab ->
                    when (tab) {
                        CloneTab.CLONE -> {
                            val detectedScript = remember(scriptText) { MakhrajHelper.detectScript(scriptText) }
                            val chunksCount = remember(scriptText) {
                                if (scriptText.isBlank()) 0 else cloneEngine.splitCloneChunks(scriptText.trim(), 190).size
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                // 1. ACTIVE SAVED VOICE HERO CARD
                                ActiveVoiceHeroCard(
                                    selectedProfile = selectedProfile,
                                    totalVoices = profiles.size,
                                    isRecording = isRecording,
                                    recordingSeconds = recordingSeconds,
                                    micAmplitude = micAmplitude,
                                    isProcessing = isProcessingSample,
                                    onSwitchVoice = { showVoicePickerSheet = true },
                                    onAddNewVoice = { activeTab = CloneTab.MY_VOICES },
                                    onPreviewVoice = { prof ->
                                        player.playFile(File(prof.filePath), prof.name, "Saved Reference Voice • ${prof.durationSec}s")
                                    },
                                    onQuickRecord = { startOrStopRecording() },
                                    onQuickUpload = { audioPickerLauncher.launch("audio/*") }
                                )

                                // 2. LANGUAGE & UNLIMITED COLAB / HF ENGINE CARD
                                CleanCard {
                                    AnimatedSelectorTrigger(
                                        label = "Language & Makhraj",
                                        valueTitle = selectedLang.name,
                                        valueSubtitle = selectedLang.nativeName,
                                        icon = Icons.Rounded.Language,
                                        badgeText = if (makhrajGuard) "MAKHRAJ ON" else "AUTO",
                                        isExpanded = showLangSheet,
                                        onClick = { showLangSheet = true }
                                    )

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Text(
                                        text = "CLONE SERVER MODE",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.9.sp,
                                        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                                    )

                                    val isColabSelected = cloneBackend == CloneBackend.COLAB_CUSTOM
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            onClick = {
                                                cloneBackend = CloneBackend.COLAB_CUSTOM
                                                profileManager.setCloneBackend(CloneBackend.COLAB_CUSTOM)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                            shape = RoundedCornerShape(13.dp),
                                            color = if (isColabSelected) colors.emeraldSoft else colors.canvasLight,
                                            border = BorderStroke(1.dp, if (isColabSelected) colors.emerald else colors.borderLight)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Bolt,
                                                    null,
                                                    tint = if (isColabSelected) colors.emerald else colors.textSecondary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    "Colab Unlimited",
                                                    color = if (isColabSelected) colors.emerald else colors.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        Surface(
                                            onClick = {
                                                if (cloneBackend == CloneBackend.COLAB_CUSTOM) {
                                                    cloneBackend = CloneBackend.AUTO_SMART
                                                    profileManager.setCloneBackend(CloneBackend.AUTO_SMART)
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                            shape = RoundedCornerShape(13.dp),
                                            color = if (!isColabSelected) colors.accentSoft else colors.canvasLight,
                                            border = BorderStroke(1.dp, if (!isColabSelected) colors.accentPrimary else colors.borderLight)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Memory,
                                                    null,
                                                    tint = if (!isColabSelected) colors.accentPrimary else colors.textSecondary,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    "Free HF Cloud",
                                                    color = if (!isColabSelected) colors.accentPrimary else colors.textPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isColabSelected,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 12.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(colors.canvasLight)
                                                .border(1.dp, colors.borderLight, RoundedCornerShape(16.dp))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "FREE COLAB T4 GPU SERVER",
                                                    color = colors.emerald,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.7.sp
                                                )
                                                CleanBadge(
                                                    text = if (colabStatusText.startsWith("Connected")) "ONLINE" else "NO LIMIT",
                                                    color = colors.emerald
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Surface(
                                                    onClick = {
                                                        try {
                                                            val notebookUrl = "https://colab.research.google.com/github/haqjamat-cyber/AwazAi/blob/main/colab/AwazAI_Colab_Server.ipynb"
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(notebookUrl)))
                                                        } catch (e: Exception) {
                                                            Toast.makeText(context, "Browser open error: ${e.message}", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(42.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = colors.accentSoft,
                                                    border = BorderStroke(1.dp, colors.accentBorder)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.Center
                                                    ) {
                                                        Icon(Icons.Rounded.OpenInNew, null, tint = colors.accentPrimary, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("1. Open Colab GPU", color = colors.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    }
                                                }

                                                Surface(
                                                    onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                                        if (clipText.startsWith("http")) {
                                                            colabUrl = clipText
                                                            profileManager.saveColabUrl(clipText)
                                                            colabStatusText = ""
                                                            Toast.makeText(context, "Colab URL paste & save ho gaya!", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, "Clipboard mein koi https:// URL nahi mila.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    modifier = Modifier.height(42.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = colors.cardSurface,
                                                    border = BorderStroke(1.dp, colors.borderLight)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.Center,
                                                        modifier = Modifier.padding(horizontal = 12.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.ContentPaste, null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                                        Spacer(modifier = Modifier.width(5.dp))
                                                        Text("2. Paste", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                                    }
                                                }
                                            }

                                            OutlinedTextField(
                                                value = colabUrl,
                                                onValueChange = {
                                                    colabUrl = it
                                                    profileManager.saveColabUrl(it)
                                                    colabStatusText = ""
                                                },
                                                placeholder = {
                                                    Text("https://xxxx.trycloudflare.com", color = colors.textMuted, fontSize = 12.5.sp)
                                                },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                trailingIcon = {
                                                    IconButton(
                                                        enabled = !isTestingColab && colabUrl.isNotBlank(),
                                                        onClick = {
                                                            scope.launch {
                                                                isTestingColab = true
                                                                try {
                                                                    statusMessage = "Colab GPU server check ho raha hai..."
                                                                    isErrorStatus = false
                                                                    val ok = cloneEngine.testCustomServer(colabUrl, hfToken)
                                                                    colabStatusText = ok
                                                                    statusMessage = ok
                                                                    Toast.makeText(context, ok, Toast.LENGTH_SHORT).show()
                                                                } catch (e: Exception) {
                                                                    colabStatusText = ""
                                                                    statusMessage = "Colab connect nahi hua: ${e.message}"
                                                                    isErrorStatus = true
                                                                } finally {
                                                                    isTestingColab = false
                                                                }
                                                            }
                                                        }
                                                    ) {
                                                        if (isTestingColab) {
                                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.emerald)
                                                        } else {
                                                            Icon(Icons.Rounded.CloudDone, "Test Connection", tint = colors.emerald)
                                                        }
                                                    }
                                                },
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = colors.emerald,
                                                    unfocusedBorderColor = colors.borderLight,
                                                    focusedContainerColor = colors.cardSurface,
                                                    unfocusedContainerColor = colors.cardSurface,
                                                    focusedTextColor = colors.textPrimary,
                                                    unfocusedTextColor = colors.textPrimary
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Text(
                                                text = if (colabStatusText.isNotBlank()) colabStatusText
                                                else "Colab mein T4 GPU chunein -> 1 Play button dabayein -> trycloudflare link copy karke Paste kar dein.",
                                                color = if (colabStatusText.startsWith("Connected")) colors.emerald else colors.textMuted,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = !isColabSelected,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        Column(modifier = Modifier.padding(top = 12.dp)) {
                                            AnimatedSelectorTrigger(
                                                label = "HF Cloud Model",
                                                valueTitle = cloneBackend.title,
                                                valueSubtitle = cloneBackend.subtitle,
                                                icon = Icons.Rounded.Memory,
                                                badgeText = cloneBackend.badge,
                                                isExpanded = showModelSheet,
                                                onClick = { showModelSheet = true }
                                            )
                                        }
                                    }
                                }

                                // 3. UNLIMITED SCRIPT + MAKHRAJ GUARD CARD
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
                                            CleanBadge("UNLIMITED", colors.emerald)
                                        }
                                        if (scriptText.isNotEmpty()) {
                                            Text(
                                                text = "Clear",
                                                color = colors.accentPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.clickable { scriptText = "" }
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    OutlinedTextField(
                                        value = scriptText,
                                        onValueChange = { scriptText = it },
                                        placeholder = {
                                            Text(
                                                "Yahan jitni chahein lambi script likhein ya paste karein...",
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

                                    Spacer(modifier = Modifier.height(10.dp))

                                    // Makhraj Quick-Insert Bar (Nukta for Hindi / Harakaat for Arabic & Urdu)
                                    val chips = if (selectedLang.code in listOf("ar", "ur") || detectedScript == "Arabic/Urdu") {
                                        MakhrajHelper.arabicHarakaatChips
                                    } else {
                                        MakhrajHelper.hindiNuktaChips
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            onClick = {
                                                makhrajGuard = !makhrajGuard
                                                profileManager.setMakhrajGuardEnabled(makhrajGuard)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (makhrajGuard) colors.emeraldSoft else colors.canvasLight,
                                            border = BorderStroke(1.dp, if (makhrajGuard) colors.emerald else colors.borderLight)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Verified,
                                                    null,
                                                    tint = if (makhrajGuard) colors.emerald else colors.textMuted,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    if (makhrajGuard) "Makhraj ON" else "Makhraj OFF",
                                                    color = if (makhrajGuard) colors.emerald else colors.textSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        chips.forEach { sym ->
                                            Surface(
                                                onClick = { scriptText += sym },
                                                shape = RoundedCornerShape(10.dp),
                                                color = colors.canvasLight,
                                                border = BorderStroke(1.dp, colors.borderLight)
                                            ) {
                                                Text(
                                                    text = sym,
                                                    color = colors.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${scriptText.length} chars • $detectedScript",
                                            color = colors.textMuted,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = if (chunksCount > 1) "Full Merge: $chunksCount parts" else "Crisp Single Part",
                                            color = colors.accentPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    Text(
                                        text = MakhrajHelper.getMakhrajTip(selectedLang.code, detectedScript),
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }

                                // 4. EXACT VOICE FIDELITY & PRESETS CARD
                                CleanCard {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Tune, null, tint = colors.accentPrimary, modifier = Modifier.size(18.dp))
                                        Text(
                                            "EXACT VOICE & MAKHRAJ TUNING",
                                            color = colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.8.sp
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ClonePreset.entries.forEach { preset ->
                                            val sel = preset == activePreset
                                            Surface(
                                                onClick = {
                                                    activePreset = preset
                                                    voiceSimilarity = preset.similarity
                                                    expressiveness = preset.expressiveness
                                                    makhrajCrispness = preset.makhrajCrispness
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (sel) colors.accentSoft else colors.canvasLight,
                                                border = BorderStroke(1.dp, if (sel) colors.accentPrimary else colors.borderLight)
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Text(
                                                        preset.title,
                                                        color = if (sel) colors.accentPrimary else colors.textPrimary,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        preset.subtitle,
                                                        color = colors.textMuted,
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    TuningSliderRow(
                                        label = "Exact Voice Match (Same Awaaz)",
                                        valueText = "${(voiceSimilarity * 100).roundToInt()}%",
                                        value = voiceSimilarity,
                                        range = 0.25f..1.0f,
                                        onValueChange = { voiceSimilarity = it }
                                    )

                                    TuningSliderRow(
                                        label = "Makhraj Clarity (Saaf Talaffuz)",
                                        valueText = "${(makhrajCrispness * 100).roundToInt()}%",
                                        value = makhrajCrispness,
                                        range = 0.2f..1.0f,
                                        onValueChange = { makhrajCrispness = it }
                                    )

                                    TuningSliderRow(
                                        label = "Emotion / Expressiveness",
                                        valueText = "${(expressiveness * 100).roundToInt()}%",
                                        value = expressiveness,
                                        range = 0.15f..1.0f,
                                        onValueChange = { expressiveness = it }
                                    )
                                }

                                // 5. GENERATE CLONED VOICE CTA
                                PrimaryActionButton(
                                    text = if (isCloning) "Cloning Exact Voice..." else "Generate Cloned Audio",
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
                                            statusMessage = "Pehle apni ya kisi ki awaaz record ya upload karke save karein!"
                                            isErrorStatus = true
                                            return@PrimaryActionButton
                                        }
                                        if (scriptText.isBlank()) {
                                            statusMessage = "Pehle script likhein jise aap clone karwana chahte hain!"
                                            isErrorStatus = true
                                            return@PrimaryActionButton
                                        }
                                        isCloning = true
                                        isErrorStatus = false
                                        statusMessage = "Makhraj check aur voice cloning shuru ho rahi hai..."
                                        scope.launch {
                                            try {
                                                val prepared = MakhrajHelper.prepareScript(
                                                    rawText = scriptText,
                                                    selectedLang = selectedLang,
                                                    makhrajGuardEnabled = makhrajGuard,
                                                    makhrajCrispness = makhrajCrispness
                                                )
                                                val outFile = File(
                                                    profileManager.historyDir,
                                                    "clone_${System.currentTimeMillis()}.wav"
                                                )
                                                val res = cloneEngine.cloneUnlimited(
                                                    backend = cloneBackend,
                                                    customUrl = if (cloneBackend == CloneBackend.COLAB_CUSTOM) colabUrl else "",
                                                    hfToken = hfToken,
                                                    referenceAudio = File(refProf.filePath),
                                                    preparedScript = prepared,
                                                    sampleTranscript = refProf.sampleTranscript,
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
                                                    title = scriptText.trim().take(42),
                                                    voiceLabel = "${refProf.name} • ${res.backendUsed}",
                                                    filePath = res.file.absolutePath,
                                                    partsCount = res.partsCount
                                                )
                                                profileManager.addHistory(item)
                                                historyItems = profileManager.getHistory()
                                                player.playFile(res.file, item.title, item.voiceLabel)
                                                val pInfo = if (res.partsCount > 1) " (${res.partsCount} parts merged)" else ""
                                                statusMessage = "Ready: ${refProf.name}$pInfo • Niche se Save ya Share karein."
                                                isErrorStatus = false
                                            } catch (e: Exception) {
                                                statusMessage = e.message ?: "Voice cloning fail ho gayi. Dobara try karein."
                                                isErrorStatus = true
                                            } finally {
                                                isCloning = false
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        CloneTab.MY_VOICES -> {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                // ADD NEW VOICE TO UNLIMITED VAULT CARD
                                CleanCard(highlightAccent = true) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.Add, null, tint = colors.accentPrimary, modifier = Modifier.size(20.dp))
                                            Text(
                                                "NAYI AWAAZ SAVE KAREIN",
                                                color = colors.accentPrimary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp
                                            )
                                        }
                                        CleanBadge("UNLIMITED VAULT", colors.emerald)
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    OutlinedTextField(
                                        value = newVoiceNameDraft,
                                        onValueChange = { newVoiceNameDraft = it },
                                        placeholder = {
                                            Text("Voice ka naam likhein (jaise: Meri Awaaz, Qari Sahab...)", color = colors.textMuted, fontSize = 13.sp)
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
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        VoiceCatalog.voiceTags.forEach { t ->
                                            val sel = t == newVoiceTagDraft
                                            Surface(
                                                onClick = { newVoiceTagDraft = t },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (sel) colors.accentSoft else colors.canvasLight,
                                                border = BorderStroke(1.dp, if (sel) colors.accentPrimary else colors.borderLight)
                                            ) {
                                                Text(
                                                    text = t,
                                                    color = if (sel) colors.accentPrimary else colors.textSecondary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            onClick = { startOrStopRecording() },
                                            enabled = !isProcessingSample,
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
                                            enabled = !isProcessingSample && !isRecording,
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
                                        Column(modifier = Modifier.padding(top = 12.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(colors.surfaceMuted)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(micAmplitude.coerceIn(0.06f, 1f))
                                                        .height(8.dp)
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(colors.primaryGradient)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                "Best quality ke liye 10–15 sec saaf awaaz record karke Stop dabayein.",
                                                color = colors.roseError,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }

                                    if (isProcessingSample) {
                                        Row(
                                            modifier = Modifier.padding(top = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accentPrimary)
                                            Text("Audio clean aur 24kHz HD ban raha hai...", color = colors.accentPrimary, fontSize = 12.sp)
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            "Auto Audio Cleaner: Har uploaded ya recorded awaaz se extra silence hatakar clean 24kHz HD mein save kiya jata hai, taaki exact same awaaz mile.",
                                            color = colors.textMuted,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }

                                // ALL SAVED VOICES LIST (UNLIMITED!)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "SAVED VOICES (${profiles.size})",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp
                                    )
                                    Text(
                                        "Tap karke Clone karein",
                                        color = colors.accentPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (profiles.isEmpty()) {
                                    CleanCard {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 22.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Icon(
                                                Icons.Rounded.RecordVoiceOver,
                                                null,
                                                tint = colors.accentPrimary.copy(alpha = 0.55f),
                                                modifier = Modifier.size(44.dp)
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text("Abhi koi voice save nahi hai", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "Upar Record Mic ya Upload Audio se apni pehli voice save karein — phir hamesha 1 tap mein use karein.",
                                                color = colors.textSecondary,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                } else {
                                    profiles.forEach { prof ->
                                        val isSelected = selectedProfile?.id == prof.id
                                        CleanCard(highlightAccent = isSelected, cornerRadius = 18.dp) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(if (isSelected) colors.accentPrimary else colors.accentSoft)
                                                        .clickable {
                                                            selectVoiceProfile(prof)
                                                            activeTab = CloneTab.CLONE
                                                            statusMessage = "Selected Voice: ${prof.name} • Ab script likh kar clone karein."
                                                            isErrorStatus = false
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Mic,
                                                        null,
                                                        tint = if (isSelected) colors.onAccent else colors.accentPrimary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable {
                                                            selectVoiceProfile(prof)
                                                            activeTab = CloneTab.CLONE
                                                        }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            prof.name,
                                                            color = colors.textPrimary,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.5.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f, fill = false)
                                                        )
                                                        if (isSelected) {
                                                            CleanBadge("ACTIVE", colors.emerald)
                                                        }
                                                    }
                                                    Text(
                                                        "${prof.tag} • ${prof.durationSec}s • ${if (prof.isCleanedHd) "Clean HD" else "Audio"}",
                                                        color = colors.textSecondary,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                                IconButton(onClick = {
                                                    player.playFile(File(prof.filePath), prof.name, "Saved Reference Voice")
                                                }) {
                                                    Icon(Icons.Rounded.PlayArrow, "Preview", tint = colors.accentPrimary)
                                                }
                                                IconButton(onClick = { editingProfile = prof }) {
                                                    Icon(Icons.Rounded.Edit, "Edit", tint = colors.textSecondary, modifier = Modifier.size(19.dp))
                                                }
                                                IconButton(onClick = {
                                                    profileManager.deleteProfile(prof.id)
                                                    profiles = profileManager.getProfiles()
                                                    if (selectedProfile?.id == prof.id) {
                                                        selectedProfile = profiles.firstOrNull()
                                                    }
                                                }) {
                                                    Icon(Icons.Rounded.Delete, "Delete", tint = colors.textMuted, modifier = Modifier.size(19.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        CloneTab.LIBRARY -> {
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
                                            Text("Abhi koi cloned audio nahi hai", fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                "Jo bhi audio aap clone karenge wo yahan automatically save ho jayega.",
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
                                                        if (item.partsCount > 1) {
                                                            CleanBadge("${item.partsCount} PARTS", colors.emerald)
                                                        }
                                                    }
                                                    Text(item.voiceLabel, color = colors.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

        // Animated Slide-In Top Menu Drawer (Dark/Light Mode Toggle + Settings + Cut Button + Outside Tap Close)
        AnimatedMenuDrawerOverlay(
            visible = showMenuDrawer,
            isDarkMode = isDarkMode,
            savedVoicesCount = profiles.size,
            savedAudiosCount = historyItems.size,
            onToggleDarkMode = onToggleDarkMode,
            onOpenSettings = { showSettingsSheet = true },
            onDismiss = { showMenuDrawer = false }
        )
    }

    if (showSettingsSheet) {
        CloneSettingsSheet(
            selectedBackend = cloneBackend,
            hfToken = hfToken,
            colabUrl = colabUrl,
            makhrajGuardEnabled = makhrajGuard,
            historyCount = historyItems.size,
            onSelectBackend = { model ->
                cloneBackend = model
                profileManager.setCloneBackend(model)
                statusMessage = "Engine updated: ${model.title}"
                isErrorStatus = false
            },
            onSaveSettings = { newToken, newColab ->
                hfToken = newToken
                colabUrl = newColab
                profileManager.saveHfToken(newToken)
                profileManager.saveColabUrl(newColab)
                Toast.makeText(context, "Settings save ho gayi!", Toast.LENGTH_SHORT).show()
            },
            onToggleMakhrajGuard = { enabled ->
                makhrajGuard = enabled
                profileManager.setMakhrajGuardEnabled(enabled)
            },
            onTestColabUrl = { url ->
                scope.launch {
                    try {
                        statusMessage = "Server check ho raha hai..."
                        isErrorStatus = false
                        val ok = cloneEngine.testCustomServer(url, hfToken)
                        statusMessage = ok
                        Toast.makeText(context, ok, Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        statusMessage = "Server test fail: ${e.message}"
                        isErrorStatus = true
                    }
                }
            },
            onResetTuning = {
                activePreset = ClonePreset.EXACT_MATCH
                voiceSimilarity = ClonePreset.EXACT_MATCH.similarity
                expressiveness = ClonePreset.EXACT_MATCH.expressiveness
                makhrajCrispness = ClonePreset.EXACT_MATCH.makhrajCrispness
                Toast.makeText(context, "Exact Match tuning reset ho gayi.", Toast.LENGTH_SHORT).show()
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

    if (showVoicePickerSheet) {
        VoiceVaultPickerSheet(
            profiles = profiles,
            selectedProfile = selectedProfile,
            onSelect = { prof -> selectVoiceProfile(prof) },
            onPreview = { prof -> player.playFile(File(prof.filePath), prof.name, "Saved Reference Voice") },
            onAddNewClick = { activeTab = CloneTab.MY_VOICES },
            onDismiss = { showVoicePickerSheet = false }
        )
    }

    editingProfile?.let { prof ->
        EditVoiceProfileSheet(
            profile = prof,
            onSave = { newName, newTag, newTranscript ->
                profileManager.renameProfile(prof.id, newName, newTag, newTranscript)
                profiles = profileManager.getProfiles()
                if (selectedProfile?.id == prof.id) {
                    selectedProfile = profiles.firstOrNull { it.id == prof.id }
                }
                Toast.makeText(context, "Voice update ho gayi!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { editingProfile = null }
        )
    }

    if (showLangSheet) {
        LanguageSelectorSheet(
            languages = VoiceCatalog.languages,
            selected = selectedLang,
            onSelect = { newLang ->
                selectedLang = newLang
                if (scriptText.isBlank() || VoiceCatalog.languages.any { it.sampleText == scriptText }) {
                    scriptText = newLang.sampleText
                }
            },
            onDismiss = { showLangSheet = false }
        )
    }

    if (showModelSheet) {
        CloneModelSelectorSheet(
            selected = cloneBackend,
            onSelect = { model ->
                cloneBackend = model
                profileManager.setCloneBackend(model)
            },
            onDismiss = { showModelSheet = false }
        )
    }
}

@Composable
private fun ActiveVoiceHeroCard(
    selectedProfile: VoiceProfile?,
    totalVoices: Int,
    isRecording: Boolean,
    recordingSeconds: Int,
    micAmplitude: Float,
    isProcessing: Boolean,
    onSwitchVoice: () -> Unit,
    onAddNewVoice: () -> Unit,
    onPreviewVoice: (VoiceProfile) -> Unit,
    onQuickRecord: () -> Unit,
    onQuickUpload: () -> Unit
) {
    val colors = AwazTheme.colors
    CleanCard(highlightAccent = true) {
        if (selectedProfile == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "APNI AWAAZ ADD KAREIN",
                    color = colors.accentPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                CleanBadge("1-TIME SAVE", colors.emerald)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Ek baar 10–15 second ki saaf awaaz record ya upload karein — phir wo hamesha save rahegi aur jab chahein select karke unlimited clone karein.",
                color = colors.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onQuickRecord,
                    enabled = !isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isRecording) colors.roseSoft else colors.accentSoft,
                    border = BorderStroke(1.dp, if (isRecording) colors.roseError else colors.accentBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            null,
                            tint = if (isRecording) colors.roseError else colors.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isRecording) "Stop (${recordingSeconds}s)" else "Record Mic",
                            color = if (isRecording) colors.roseError else colors.accentPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
                Surface(
                    onClick = onQuickUpload,
                    enabled = !isProcessing && !isRecording,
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
                        Icon(Icons.Rounded.FolderOpen, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload Audio", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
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
                            .fillMaxWidth(micAmplitude.coerceIn(0.06f, 1f))
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.primaryGradient)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ACTIVE CLONE VOICE",
                    color = colors.accentPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                CleanBadge("$totalVoices SAVED", colors.emerald)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.accentSoft)
                    .border(1.dp, colors.accentBorder, RoundedCornerShape(16.dp))
                    .clickable(onClick = onSwitchVoice)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(colors.primaryGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(23.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        selectedProfile.name,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${selectedProfile.tag} • ${selectedProfile.durationSec}s • ${if (selectedProfile.isCleanedHd) "Clean 24kHz HD" else "Audio"}",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Surface(
                    onClick = { onPreviewVoice(selectedProfile) },
                    shape = CircleShape,
                    color = colors.cardSurface,
                    border = BorderStroke(1.dp, colors.borderLight),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "Preview", tint = colors.accentPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onSwitchVoice,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvasLight,
                    border = BorderStroke(1.dp, colors.borderLight)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, tint = colors.accentPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Switch Voice", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    }
                }

                Surface(
                    onClick = onAddNewVoice,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.canvasLight,
                    border = BorderStroke(1.dp, colors.borderLight)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = colors.emerald, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add New Voice", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTopHeader(
    voicesCount: Int,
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
                    text = if (voicesCount > 0) "Voice Cloning • $voicesCount Saved Voices" else "Pure AI Voice Cloning",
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
private fun SegmentedCloneTabs(
    activeTab: CloneTab,
    voicesCount: Int,
    libraryCount: Int,
    onTabSelected: (CloneTab) -> Unit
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
        CloneTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val txt by animateColorAsState(
                if (selected) colors.accentPrimary else colors.textSecondary,
                animationSpec = tween(200),
                label = "tab_txt"
            )
            val label = when (tab) {
                CloneTab.CLONE -> "Clone"
                CloneTab.MY_VOICES -> if (voicesCount > 0) "Voices ($voicesCount)" else "My Voices"
                CloneTab.LIBRARY -> if (libraryCount > 0) "Library ($libraryCount)" else "Library"
            }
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
                        text = label,
                        color = txt,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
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
                        text = state.title.ifBlank { "Cloned Audio" },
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
