package com.awazai.tts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val darkColors = darkColorScheme(
                primary = Color(0xFFD4AF37),
                onPrimary = Color(0xFF121212),
                background = Color(0xFF0E0E10),
                surface = Color(0xFF18181C),
                onBackground = Color(0xFFF2F2F2),
                onSurface = Color(0xFFF2F2F2)
            )
            MaterialTheme(colorScheme = darkColors) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AwazAiApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AwazAiApp() {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    fun stopAudio() {
        mediaPlayer?.let {
            runCatching {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
        isPlaying = false
    }

    fun playAudio(file: File) {
        stopAudio()
        val mp = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { isPlaying = false }
            prepare()
            start()
        }
        mediaPlayer = mp
        isPlaying = true
    }

    DisposableEffect(Unit) {
        onDispose { stopAudio() }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text("AwazAI", fontWeight = FontWeight.Bold)
                            Text(
                                "Neural TTS + Voice Clone Studio",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Neural Voices") }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Voice Clone") }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (selectedTab == 0) {
                NeuralVoicesTab(
                    context = context,
                    isPlaying = isPlaying,
                    onPlay = ::playAudio,
                    onStop = ::stopAudio
                )
            } else {
                VoiceCloneTab(
                    context = context,
                    isPlaying = isPlaying,
                    onPlay = ::playAudio,
                    onStop = ::stopAudio
                )
            }
        }
    }
}

@Composable
private fun NeuralVoicesTab(
    context: Context,
    isPlaying: Boolean,
    onPlay: (File) -> Unit,
    onStop: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val engine = remember { EdgeTtsEngine(context.cacheDir) }

    var selectedLanguage by remember { mutableStateOf(AppLanguage.HINDI) }
    var selectedVoice by remember { mutableStateOf(VoiceCatalog.voicesFor(AppLanguage.HINDI).first()) }
    var textInput by remember { mutableStateOf(AppLanguage.HINDI.sampleText) }
    var speedPercent by remember { mutableFloatStateOf(0f) }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Ready — Online Neural Engine (Hindi, Urdu, Bengali, English)") }
    var lastAudioFile by remember { mutableStateOf<File?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Language chuno", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppLanguage.entries) { lang ->
                FilterChip(
                    selected = selectedLanguage == lang,
                    onClick = {
                        selectedLanguage = lang
                        selectedVoice = VoiceCatalog.voicesFor(lang).first()
                        textInput = lang.sampleText
                    },
                    label = { Text(lang.label) }
                )
            }
        }

        Text("Voice chuno", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(VoiceCatalog.voicesFor(selectedLanguage)) { voice ->
                FilterChip(
                    selected = selectedVoice.id == voice.id,
                    onClick = { selectedVoice = voice },
                    label = { Text("${voice.displayName} • ${voice.gender}") }
                )
            }
        }

        OutlinedTextField(
            value = textInput,
            onValueChange = { textInput = it },
            label = { Text("Yahan text likho ya paste karo") },
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp),
            maxLines = 6
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Speed", style = MaterialTheme.typography.labelLarge)
            val rounded = speedPercent.roundToInt()
            Text(if (rounded >= 0) "+$rounded%" else "$rounded%")
        }
        Slider(
            value = speedPercent,
            onValueChange = { speedPercent = it },
            valueRange = -40f..40f
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        isLoading = true
                        statusMessage = "Voice generate ho rahi hai..."
                        try {
                            val file = engine.synthesize(
                                text = textInput,
                                voiceId = selectedVoice.id,
                                ratePercent = speedPercent.roundToInt()
                            )
                            lastAudioFile = file
                            statusMessage = "Ready! (${file.length() / 1024} KB cached)"
                            onPlay(file)
                        } catch (e: Exception) {
                            statusMessage = "Error: ${e.message}"
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading && textInput.isNotBlank(),
                modifier = Modifier.weight(1f)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Generate & Play")
                }
            }

            if (isPlaying) {
                OutlinedButton(onClick = onStop) { Text("Stop") }
            } else if (lastAudioFile != null) {
                OutlinedButton(onClick = { lastAudioFile?.let(onPlay) }) { Text("Replay") }
            }
        }

        if (lastAudioFile != null) {
            OutlinedButton(
                onClick = {
                    lastAudioFile?.let { file ->
                        statusMessage = runCatching {
                            val saved = AudioExporter.saveToDownloads(context, file, "AwazAI_Neural")
                            "Saved: $saved"
                        }.getOrElse { "Save error: ${it.message}" }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Download MP3")
            }
        }

        StatusCard(statusMessage)
    }
}

@Composable
private fun VoiceCloneTab(
    context: Context,
    isPlaying: Boolean,
    onPlay: (File) -> Unit,
    onStop: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("awazai_prefs", Context.MODE_PRIVATE) }
    val profileManager = remember { VoiceProfileManager(context.filesDir) }
    val recorder = remember { WavAudioRecorder(context.cacheDir) }
    val cloneEngine = remember { VoiceCloneEngine(context.cacheDir) }

    var backend by remember {
        val saved = prefs.getString("clone_backend", CloneBackend.HUGGINGFACE_SPACE.name)
        mutableStateOf(
            runCatching { CloneBackend.valueOf(saved ?: "") }
                .getOrDefault(CloneBackend.HUGGINGFACE_SPACE)
        )
    }
    var spaceUrl by remember {
        mutableStateOf(
            prefs.getString("hf_space_url", VoiceCatalog.spacePresets.first().url).orEmpty()
        )
    }
    var hfToken by remember {
        mutableStateOf(prefs.getString("hf_token", "").orEmpty())
    }
    var colabUrl by remember {
        mutableStateOf(prefs.getString("colab_url", "").orEmpty())
    }

    var profiles by remember { mutableStateOf(profileManager.listProfiles()) }
    var selectedProfile by remember { mutableStateOf(profiles.firstOrNull()) }
    var newProfileName by remember { mutableStateOf("Meri Awaaz") }

    var isRecording by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }

    var selectedLanguage by remember { mutableStateOf(AppLanguage.HINDI) }
    var textInput by remember { mutableStateOf(AppLanguage.HINDI.sampleText) }
    var refTextInput by remember { mutableStateOf("") }
    var exaggeration by remember { mutableFloatStateOf(0.5f) }

    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember {
        mutableStateOf("Step 1: 5-10 sec awaaz record ya pick karo. Step 2: Text likho. Step 3: Clone & Play dabao.")
    }
    var lastClonedFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordSeconds = 0
            while (isRecording) {
                delay(1000)
                recordSeconds++
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecording) recorder.cancel()
        }
    }

    fun startMicRecording() {
        runCatching {
            onStop()
            recorder.startRecording()
            isRecording = true
            statusMessage = "Recording chal rahi hai... 6-10 second saaf awaaz mein bolo."
        }.onFailure {
            isRecording = false
            statusMessage = "Mic error: ${it.message}"
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startMicRecording()
        } else {
            statusMessage = "Mic permission chahiye recording ke liye."
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val profile = profileManager.importFromUri(
                    context.contentResolver,
                    uri,
                    newProfileName
                )
                profiles = profileManager.listProfiles()
                selectedProfile = profile
                statusMessage = "Voice profile saved: ${profile.name}"
            }.onFailure {
                statusMessage = "Import error: ${it.message}"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Backend Switcher (HF Space vs Google Colab)
        Text("Backend Engine Switch", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CloneBackend.entries.forEach { option ->
                FilterChip(
                    selected = backend == option,
                    onClick = {
                        backend = option
                        prefs.edit().putString("clone_backend", option.name).apply()
                    },
                    label = { Text(option.label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Backend config card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    backend.subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                if (backend == CloneBackend.HUGGINGFACE_SPACE) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(VoiceCatalog.spacePresets) { preset ->
                            FilterChip(
                                selected = spaceUrl.trim().equals(preset.url, ignoreCase = true),
                                onClick = {
                                    spaceUrl = preset.url
                                    prefs.edit().putString("hf_space_url", preset.url).apply()
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = spaceUrl,
                        onValueChange = {
                            spaceUrl = it
                            prefs.edit().putString("hf_space_url", it).apply()
                        },
                        label = { Text("Hugging Face Space URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = hfToken,
                        onValueChange = {
                            hfToken = it
                            prefs.edit().putString("hf_token", it).apply()
                        },
                        label = { Text("HF Token (Optional — zyada free quota ke liye)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = colabUrl,
                        onValueChange = {
                            colabUrl = it
                            prefs.edit().putString("colab_url", it).apply()
                        },
                        label = { Text("Colab Tunnel URL (https://xxxx.trycloudflare.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "ZIP mein mila AwazAI_Colab_Server.ipynb Colab par chalao",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    statusMessage = "Colab server check ho raha hai..."
                                    statusMessage = runCatching {
                                        cloneEngine.testColabServer(colabUrl)
                                    }.getOrElse { "Connection fail: ${it.message}" }
                                }
                            },
                            enabled = colabUrl.isNotBlank() && !isLoading
                        ) {
                            Text("Test")
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // 2. Voice Profile Recorder & Picker
        Text("Voice Sample (5–10 sec)", style = MaterialTheme.typography.labelLarge)

        OutlinedTextField(
            value = newProfileName,
            onValueChange = { newProfileName = it },
            label = { Text("Voice Profile ka naam (jaise: Meri Awaaz)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!isRecording) {
                Button(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            startMicRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Mic Record")
                }
            } else {
                Button(
                    onClick = {
                        runCatching {
                            val target = profileManager.targetWavFile(newProfileName)
                            val savedFile = recorder.stopAndSaveWav(target)
                            isRecording = false
                            profiles = profileManager.listProfiles()
                            selectedProfile = profiles.firstOrNull { it.file.absolutePath == savedFile.absolutePath }
                                ?: profiles.firstOrNull()
                            statusMessage = "Saved '${selectedProfile?.name}' (${recordSeconds}s WAV)"
                        }.onFailure {
                            isRecording = false
                            statusMessage = "Recording error: ${it.message}"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Stop (${recordSeconds}s)")
                }
            }

            OutlinedButton(
                onClick = { audioPickerLauncher.launch("audio/*") },
                enabled = !isRecording,
                modifier = Modifier.weight(1f)
            ) {
                Text("Audio Pick Karo")
            }
        }

        // Saved Voice Profiles list
        if (profiles.isNotEmpty()) {
            Text("Saved Voice Profiles", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(profiles) { profile ->
                    FilterChip(
                        selected = selectedProfile?.file?.absolutePath == profile.file.absolutePath,
                        onClick = { selectedProfile = profile },
                        label = { Text(profile.name) }
                    )
                }
            }
            selectedProfile?.let { current ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = { onPlay(current.file) }) {
                        Text("Sample Suno")
                    }
                    TextButton(
                        onClick = {
                            onStop()
                            profileManager.deleteProfile(current)
                            profiles = profileManager.listProfiles()
                            selectedProfile = profiles.firstOrNull()
                            statusMessage = "Profile delete ho gayi."
                        }
                    ) {
                        Text("Delete", color = Color(0xFFEF5350))
                    }
                }
            }
        }

        HorizontalDivider()

        // 3. Language & Text to Clone
        Text("Language & Text", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppLanguage.entries) { lang ->
                FilterChip(
                    selected = selectedLanguage == lang,
                    onClick = {
                        selectedLanguage = lang
                        textInput = lang.sampleText
                    },
                    label = { Text(lang.label) }
                )
            }
        }

        OutlinedTextField(
            value = textInput,
            onValueChange = { textInput = it },
            label = { Text("Cloned awaaz mein kya bulwana hai?") },
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp),
            maxLines = 5
        )

        if (backend == CloneBackend.HUGGINGFACE_SPACE && spaceUrl.contains("indicf5", ignoreCase = true)) {
            OutlinedTextField(
                value = refTextInput,
                onValueChange = { refTextInput = it },
                label = { Text("Sample Audio mein kya bola gaya hai (IndicF5 ke liye)") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Voice Emotion / Expressiveness", style = MaterialTheme.typography.labelLarge)
            Text("${(exaggeration * 100).roundToInt()}%")
        }
        Slider(
            value = exaggeration,
            onValueChange = { exaggeration = it },
            valueRange = 0.2f..1.0f
        )

        // Generate & Play Clone
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val refProfile = selectedProfile
                    if (refProfile == null) {
                        statusMessage = "Pehle koi voice sample record ya pick karo."
                        return@Button
                    }
                    scope.launch {
                        isLoading = true
                        statusMessage = if (backend == CloneBackend.COLAB_SERVER) {
                            "Google Colab GPU par voice clone ho rahi hai..."
                        } else {
                            "Hugging Face Space par voice clone ho rahi hai (15-45s lag sakte hain)..."
                        }
                        try {
                            val outFile = if (backend == CloneBackend.COLAB_SERVER) {
                                cloneEngine.cloneViaColab(
                                    serverUrl = colabUrl,
                                    referenceAudio = refProfile.file,
                                    text = textInput,
                                    languageCode = selectedLanguage.cloneLangCode,
                                    exaggeration = exaggeration
                                )
                            } else {
                                cloneEngine.cloneViaHuggingFaceSpace(
                                    spaceUrl = spaceUrl,
                                    hfToken = hfToken,
                                    referenceAudio = refProfile.file,
                                    text = textInput,
                                    referenceText = refTextInput,
                                    languageCode = selectedLanguage.cloneLangCode,
                                    exaggeration = exaggeration
                                )
                            }
                            lastClonedFile = outFile
                            statusMessage = "Clone Ready! (${outFile.length() / 1024} KB)"
                            onPlay(outFile)
                        } catch (e: Exception) {
                            statusMessage = "Error: ${e.message}"
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading && !isRecording && textInput.isNotBlank() && selectedProfile != null,
                modifier = Modifier.weight(1f)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Clone & Play")
                }
            }

            if (isPlaying) {
                OutlinedButton(onClick = onStop) { Text("Stop") }
            } else if (lastClonedFile != null) {
                OutlinedButton(onClick = { lastClonedFile?.let(onPlay) }) { Text("Replay") }
            }
        }

        if (lastClonedFile != null) {
            OutlinedButton(
                onClick = {
                    lastClonedFile?.let { file ->
                        statusMessage = runCatching {
                            val saved = AudioExporter.saveToDownloads(context, file, "AwazAI_Clone")
                            "Saved: $saved"
                        }.getOrElse { "Save error: ${it.message}" }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Download Cloned Audio")
            }
        }

        StatusCard(statusMessage)
    }
}

@Composable
private fun StatusCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "Status",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
