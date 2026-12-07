package com.awazai.tts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AnimatedMenuDrawerOverlay(
    visible: Boolean,
    isDarkMode: Boolean,
    savedCount: Int,
    activeApisCount: Int,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AwazTheme.colors

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (colors.isDark) 0.62f else 0.36f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                initialOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(300, easing = FastOutSlowInEasing)
            ) + fadeIn(tween(220)),
            exit = slideOutHorizontally(
                targetOffsetX = { fullWidth -> fullWidth },
                animationSpec = tween(240, easing = FastOutSlowInEasing)
            ) + fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                modifier = Modifier
                    .width(298.dp)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                color = colors.cardSurface,
                shadowElevation = 16.dp,
                border = BorderStroke(1.dp, colors.borderLight)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.brandIconGradient),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "AwazAI",
                                    color = colors.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Menu",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                        }

                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = colors.canvasLight,
                            border = BorderStroke(1.dp, colors.borderLight),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close menu",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.borderLight)

                    // 1. Dark & Light Mode Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.canvasLight)
                            .border(1.dp, colors.borderLight, RoundedCornerShape(18.dp))
                            .clickable { onToggleDarkMode(!isDarkMode) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = isDarkMode,
                                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                                label = "theme_icon"
                            ) { dark ->
                                Icon(
                                    imageVector = if (dark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                    contentDescription = null,
                                    tint = colors.accentPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isDarkMode) "Dark Mode" else "Light Mode",
                                color = colors.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isDarkMode) "Dark theme on" else "Clean white on",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }

                        Switch(
                            checked = isDarkMode,
                            onCheckedChange = onToggleDarkMode,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = colors.accentPrimary,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.surfaceMuted,
                                uncheckedBorderColor = colors.borderLight
                            )
                        )
                    }

                    // 2. Settings (Engine + API Keys + Storage)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.canvasLight)
                            .border(1.dp, colors.borderLight, RoundedCornerShape(18.dp))
                            .clickable {
                                onDismiss()
                                onOpenSettings()
                            }
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Settings",
                                    color = colors.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (activeApisCount > 0) {
                                    CleanBadge("$activeApisCount API", colors.emerald)
                                }
                            }
                            Text(
                                text = "API keys, voice engine & storage",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }

                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.canvasLight)
                            .border(1.dp, colors.borderLight, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "AwazAI • v6.0",
                            color = colors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$savedCount saved audios • Full-Script Audio Stitcher",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    selectedEngineMode: TtsEngineMode,
    apiCredentials: ApiCredentials,
    historyCount: Int,
    onSelectEngineMode: (TtsEngineMode) -> Unit,
    onSaveApiCredentials: (ApiCredentials) -> Unit,
    onResetTuning: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AwazTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var elKey by remember(apiCredentials) { mutableStateOf(apiCredentials.elevenLabsKey) }
    var elVoiceId by remember(apiCredentials) { mutableStateOf(apiCredentials.elevenLabsVoiceId) }
    var sarvamKey by remember(apiCredentials) { mutableStateOf(apiCredentials.sarvamApiKey) }
    var fishKey by remember(apiCredentials) { mutableStateOf(apiCredentials.fishApiKey) }
    var fishRefId by remember(apiCredentials) { mutableStateOf(apiCredentials.fishReferenceId) }
    var hfToken by remember(apiCredentials) { mutableStateOf(apiCredentials.hfToken) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Settings, null, tint = colors.accentPrimary)
                    Text("Settings", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = colors.textSecondary)
                }
            }

            Text(
                text = "VOICE ENGINE MODE",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.9.sp
            )

            TtsEngineMode.entries.forEach { mode ->
                val isSelected = mode == selectedEngineMode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) colors.accentSoft else colors.canvasLight)
                        .border(
                            1.dp,
                            if (isSelected) colors.accentPrimary else colors.borderLight,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectEngineMode(mode) }
                        .padding(13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = mode.title,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            CleanBadge(
                                text = mode.badge,
                                color = if (mode == TtsEngineMode.ELEVENLABS_API || mode == TtsEngineMode.SARVAM_API || mode == TtsEngineMode.FISH_AUDIO_API) {
                                    colors.emerald
                                } else {
                                    colors.accentPrimary
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = mode.subtitle,
                            color = colors.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    if (isSelected) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentPrimary)
                    }
                }
            }

            HorizontalDivider(color = colors.borderLight)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Key, null, tint = colors.accentPrimary, modifier = Modifier.size(18.dp))
                Text(
                    text = "HUMAN AI API KEYS (OPTIONAL)",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.9.sp
                )
            }

            Text(
                text = "Apni free API key yahan save karein — Auto Smart mode mein app apne aap realistic human voices use karega.",
                color = colors.textMuted,
                fontSize = 11.5.sp
            )

            // ElevenLabs API Key
            ApiKeyInputCard(
                title = "ElevenLabs API Key",
                badge = if (elKey.isNotBlank()) "ACTIVE" else "10K/MO FREE",
                badgeColor = if (elKey.isNotBlank()) colors.emerald else colors.accentPrimary,
                value = elKey,
                placeholder = "sk_...",
                isSecret = true,
                onValueChange = { elKey = it }
            )

            if (elKey.isNotBlank()) {
                ApiKeyInputCard(
                    title = "ElevenLabs Custom Voice ID (Optional)",
                    badge = "AUTO IF EMPTY",
                    badgeColor = colors.textSecondary,
                    value = elVoiceId,
                    placeholder = "Khali chhodein ya Voice ID daalein",
                    isSecret = false,
                    onValueChange = { elVoiceId = it }
                )
            }

            // Sarvam AI API Key
            ApiKeyInputCard(
                title = "Sarvam AI API Key (Indian Voices)",
                badge = if (sarvamKey.isNotBlank()) "ACTIVE" else "HINDI/DESI",
                badgeColor = if (sarvamKey.isNotBlank()) colors.emerald else colors.accentPrimary,
                value = sarvamKey,
                placeholder = "Sarvam subscription key paste karein",
                isSecret = true,
                onValueChange = { sarvamKey = it }
            )

            // Fish Audio API Key
            ApiKeyInputCard(
                title = "Fish Audio API Key",
                badge = if (fishKey.isNotBlank()) "ACTIVE" else "8K/MO FREE",
                badgeColor = if (fishKey.isNotBlank()) colors.emerald else colors.accentPrimary,
                value = fishKey,
                placeholder = "Fish Audio Bearer key paste karein",
                isSecret = true,
                onValueChange = { fishKey = it }
            )

            if (fishKey.isNotBlank()) {
                ApiKeyInputCard(
                    title = "Fish Audio Model / Voice ID (Optional)",
                    badge = "CUSTOM VOICE",
                    badgeColor = colors.textSecondary,
                    value = fishRefId,
                    placeholder = "fish.audio voice model ID",
                    isSecret = false,
                    onValueChange = { fishRefId = it }
                )
            }

            // Hugging Face Free Token (Daily Reset Quota!)
            ApiKeyInputCard(
                title = "Hugging Face Token (Free Daily Quota)",
                badge = if (hfToken.isNotBlank()) "ACTIVE" else "DAILY RESET",
                badgeColor = if (hfToken.isNotBlank()) colors.emerald else colors.accentPrimary,
                value = hfToken,
                placeholder = "hf_... (Voice Clone & Kokoro ke liye)",
                isSecret = true,
                onValueChange = { hfToken = it }
            )

            PrimaryActionButton(
                text = "Save API Keys",
                leadingIcon = { Icon(Icons.Rounded.Save, null, tint = colors.onAccent, modifier = Modifier.size(19.dp)) },
                onClick = {
                    onSaveApiCredentials(
                        ApiCredentials(
                            elevenLabsKey = elKey.trim(),
                            elevenLabsVoiceId = elVoiceId.trim(),
                            sarvamApiKey = sarvamKey.trim(),
                            fishApiKey = fishKey.trim(),
                            fishReferenceId = fishRefId.trim(),
                            hfToken = hfToken.trim()
                        )
                    )
                    onDismiss()
                }
            )

            HorizontalDivider(color = colors.borderLight)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = {
                        onResetTuning()
                        onDismiss()
                    },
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
                        Icon(Icons.Rounded.RestartAlt, null, tint = colors.accentPrimary, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Tuning", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }

                Surface(
                    onClick = {
                        onClearHistory()
                        onDismiss()
                    },
                    enabled = historyCount > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (historyCount > 0) colors.roseSoft else colors.canvasLight,
                    border = BorderStroke(1.dp, if (historyCount > 0) colors.roseError.copy(alpha = 0.4f) else colors.borderLight)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.DeleteSweep,
                            null,
                            tint = if (historyCount > 0) colors.roseError else colors.textMuted,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Clear Library ($historyCount)",
                            color = if (historyCount > 0) colors.roseError else colors.textMuted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiKeyInputCard(
    title: String,
    badge: String,
    badgeColor: Color,
    value: String,
    placeholder: String,
    isSecret: Boolean,
    onValueChange: (String) -> Unit
) {
    val colors = AwazTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.canvasLight)
            .border(1.dp, colors.borderLight, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            CleanBadge(text = badge, color = badgeColor)
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = colors.textMuted, fontSize = 12.5.sp) },
            singleLine = true,
            visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = colors.borderLight,
                focusedContainerColor = colors.cardSurface,
                unfocusedContainerColor = colors.cardSurface,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun AnimatedSelectorTrigger(
    label: String,
    valueTitle: String,
    valueSubtitle: String,
    icon: ImageVector,
    badgeText: String? = null,
    isExpanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AwazTheme.colors
    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chevron_rot"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isExpanded) colors.accentPrimary else colors.borderLight,
        animationSpec = tween(220),
        label = "trigger_border"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(),
            color = colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.9.sp,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.canvasLight)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            AnimatedContent(
                targetState = Pair(valueTitle, valueSubtitle),
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                modifier = Modifier.weight(1f),
                label = "selector_text"
            ) { (title, sub) ->
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (badgeText != null) {
                            CleanBadge(text = badgeText)
                        }
                    }
                    Text(
                        text = sub,
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Open selector",
                tint = colors.textSecondary,
                modifier = Modifier
                    .size(24.dp)
                    .rotate(rotation)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSelectorSheet(
    languages: List<LanguageOption>,
    selected: LanguageOption,
    onSelect: (LanguageOption) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AwazTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

    val filtered = remember(query, languages) {
        if (query.isBlank()) languages
        else languages.filter {
            it.name.contains(query, true) || it.nativeName.contains(query, true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Language, null, tint = colors.accentPrimary)
                    Text("Language Chunein", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = colors.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search language (Hindi, Urdu, Arabic...)", color = colors.textMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textSecondary) },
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

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filtered, key = { it.code }) { lang ->
                    val isSelected = lang.code == selected.code
                    val bg by animateColorAsState(
                        if (isSelected) colors.accentSoft else colors.canvasLight,
                        label = "lang_bg"
                    )
                    val border by animateColorAsState(
                        if (isSelected) colors.accentPrimary else colors.borderLight,
                        label = "lang_border"
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(bg)
                            .border(1.dp, border, RoundedCornerShape(16.dp))
                            .clickable {
                                onSelect(lang)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) colors.accentPrimary else colors.cardSurface
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) colors.accentPrimary else colors.borderLight,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lang.tag,
                                color = if (isSelected) colors.onAccent else colors.accentPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lang.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                            Text(lang.nativeName, fontSize = 12.sp, color = colors.textSecondary)
                        }
                        AnimatedVisibility(visible = isSelected, enter = scaleIn() + fadeIn()) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentPrimary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSelectorSheet(
    voices: List<NeuralVoice>,
    selected: NeuralVoice,
    languageName: String,
    onSelect: (NeuralVoice) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AwazTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var genderFilter by remember { mutableStateOf<VoiceGender?>(null) }

    val filtered = remember(voices, genderFilter) {
        if (genderFilter == null) voices else voices.filter { it.gender == genderFilter }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.RecordVoiceOver, null, tint = colors.accentPrimary)
                    Column {
                        Text("$languageName Voices", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("${voices.size} Male & Female Neural Voices", fontSize = 12.sp, color = colors.textSecondary)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = colors.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill(
                    label = "All (${voices.size})",
                    selected = genderFilter == null,
                    accentColor = colors.accentPrimary,
                    modifier = Modifier.weight(1f)
                ) { genderFilter = null }

                FilterPill(
                    label = "Female (${voices.count { it.gender == VoiceGender.FEMALE }})",
                    selected = genderFilter == VoiceGender.FEMALE,
                    accentColor = colors.femaleAccent,
                    modifier = Modifier.weight(1f)
                ) { genderFilter = VoiceGender.FEMALE }

                FilterPill(
                    label = "Male (${voices.count { it.gender == VoiceGender.MALE }})",
                    selected = genderFilter == VoiceGender.MALE,
                    accentColor = colors.maleAccent,
                    modifier = Modifier.weight(1f)
                ) { genderFilter = VoiceGender.MALE }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(filtered, key = { it.shortName }) { voice ->
                    val isSelected = voice.shortName == selected.shortName
                    val genderColor = if (voice.gender == VoiceGender.FEMALE) colors.femaleAccent else colors.maleAccent
                    val borderColor by animateColorAsState(
                        if (isSelected) colors.accentPrimary else colors.borderLight,
                        label = "voice_border"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSelected) colors.accentSoft else colors.canvasLight
                            )
                            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                            .clickable {
                                onSelect(voice)
                                onDismiss()
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(genderColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (voice.gender == VoiceGender.FEMALE) Icons.Rounded.Face else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = genderColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = voice.displayName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary
                                )
                                CleanBadge(
                                    text = if (voice.isMultilingual) "PRO HD" else voice.gender.label.uppercase(),
                                    color = if (voice.isMultilingual) colors.accentPrimary else genderColor
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${voice.gender.label} • ${voice.style}",
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        }

                        AnimatedVisibility(visible = isSelected, enter = scaleIn() + fadeIn()) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentPrimary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloneModelSelectorSheet(
    selected: CloneBackend,
    onSelect: (CloneBackend) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AwazTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.cardSurface,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Memory, null, tint = colors.accentPrimary)
                    Text("Voice Clone Model Chunein", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = colors.textSecondary)
                }
            }

            CloneBackend.entries.forEach { model ->
                val isSelected = model == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (isSelected) colors.accentSoft else colors.canvasLight
                        )
                        .border(
                            1.dp,
                            if (isSelected) colors.accentPrimary else colors.borderLight,
                            RoundedCornerShape(18.dp)
                        )
                        .clickable {
                            onSelect(model)
                            onDismiss()
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardSurface)
                            .border(1.dp, colors.borderLight, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = colors.accentPrimary)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(model.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = colors.textPrimary)
                            CleanBadge(
                                text = model.badge,
                                color = if (model == CloneBackend.HF_CHATTERBOX) colors.emerald else colors.accentPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(model.subtitle, fontSize = 12.sp, color = colors.textSecondary)
                    }
                    if (isSelected) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = colors.accentPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = AwazTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else colors.canvasLight,
        border = BorderStroke(1.dp, if (selected) accentColor else colors.borderLight)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) accentColor else colors.textSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp
            )
        }
    }
}
