package com.awazai.tts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chevron_rot"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isExpanded) AwazColors.AccentPrimary else AwazColors.BorderLight,
        animationSpec = tween(220),
        label = "trigger_border"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(),
            color = AwazColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.9.sp,
            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(AwazColors.CanvasLight)
                .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AwazColors.AccentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AwazColors.AccentPrimary,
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
                            color = AwazColors.TextPrimary,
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
                        color = AwazColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Open selector",
                tint = AwazColors.TextSecondary,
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
        containerColor = AwazColors.PureWhite,
        contentColor = AwazColors.TextPrimary,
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
                    Icon(Icons.Rounded.Language, null, tint = AwazColors.AccentPrimary)
                    Text("Language Chunein", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AwazColors.TextPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = AwazColors.TextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search language (Hindi, Urdu, Arabic...)", color = AwazColors.TextMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AwazColors.TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AwazColors.AccentPrimary,
                    unfocusedBorderColor = AwazColors.BorderLight,
                    focusedContainerColor = AwazColors.CanvasLight,
                    unfocusedContainerColor = AwazColors.CanvasLight,
                    focusedTextColor = AwazColors.TextPrimary,
                    unfocusedTextColor = AwazColors.TextPrimary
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
                        if (isSelected) AwazColors.AccentSoft else AwazColors.CanvasLight,
                        label = "lang_bg"
                    )
                    val border by animateColorAsState(
                        if (isSelected) AwazColors.AccentPrimary else AwazColors.BorderLight,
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
                                    if (isSelected) AwazColors.AccentPrimary else AwazColors.PureWhite
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) AwazColors.AccentPrimary else AwazColors.BorderLight,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lang.tag,
                                color = if (isSelected) AwazColors.PureWhite else AwazColors.AccentPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lang.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AwazColors.TextPrimary)
                            Text(lang.nativeName, fontSize = 12.sp, color = AwazColors.TextSecondary)
                        }
                        AnimatedVisibility(visible = isSelected, enter = scaleIn() + fadeIn()) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = AwazColors.AccentPrimary)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var genderFilter by remember { mutableStateOf<VoiceGender?>(null) }

    val filtered = remember(voices, genderFilter) {
        if (genderFilter == null) voices else voices.filter { it.gender == genderFilter }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AwazColors.PureWhite,
        contentColor = AwazColors.TextPrimary,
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
                    Icon(Icons.Rounded.RecordVoiceOver, null, tint = AwazColors.AccentPrimary)
                    Column {
                        Text("$languageName Voices", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AwazColors.TextPrimary)
                        Text("${voices.size} Male & Female Neural Voices", fontSize = 12.sp, color = AwazColors.TextSecondary)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = AwazColors.TextSecondary)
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
                    accentColor = AwazColors.AccentPrimary,
                    modifier = Modifier.weight(1f)
                ) { genderFilter = null }

                FilterPill(
                    label = "Female (${voices.count { it.gender == VoiceGender.FEMALE }})",
                    selected = genderFilter == VoiceGender.FEMALE,
                    accentColor = AwazColors.FemaleAccent,
                    modifier = Modifier.weight(1f)
                ) { genderFilter = VoiceGender.FEMALE }

                FilterPill(
                    label = "Male (${voices.count { it.gender == VoiceGender.MALE }})",
                    selected = genderFilter == VoiceGender.MALE,
                    accentColor = AwazColors.MaleAccent,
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
                    val genderColor = if (voice.gender == VoiceGender.FEMALE) AwazColors.FemaleAccent else AwazColors.MaleAccent
                    val borderColor by animateColorAsState(
                        if (isSelected) AwazColors.AccentPrimary else AwazColors.BorderLight,
                        label = "voice_border"
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isSelected) AwazColors.AccentSoft else AwazColors.CanvasLight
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
                                .background(genderColor.copy(alpha = 0.12f)),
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
                                    color = AwazColors.TextPrimary
                                )
                                CleanBadge(
                                    text = if (voice.isMultilingual) "PRO HD" else voice.gender.label.uppercase(),
                                    color = if (voice.isMultilingual) AwazColors.AccentPrimary else genderColor
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${voice.gender.label} • ${voice.style}",
                                fontSize = 12.sp,
                                color = AwazColors.TextSecondary
                            )
                        }

                        AnimatedVisibility(visible = isSelected, enter = scaleIn() + fadeIn()) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = AwazColors.AccentPrimary)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AwazColors.PureWhite,
        contentColor = AwazColors.TextPrimary,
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
                    Icon(Icons.Rounded.Memory, null, tint = AwazColors.AccentPrimary)
                    Text("Voice Clone Model Chunein", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AwazColors.TextPrimary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = AwazColors.TextSecondary)
                }
            }

            CloneBackend.entries.forEach { model ->
                val isSelected = model == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (isSelected) AwazColors.AccentSoft else AwazColors.CanvasLight
                        )
                        .border(
                            1.dp,
                            if (isSelected) AwazColors.AccentPrimary else AwazColors.BorderLight,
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
                            .background(AwazColors.PureWhite)
                            .border(1.dp, AwazColors.BorderLight, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = AwazColors.AccentPrimary)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(model.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AwazColors.TextPrimary)
                            CleanBadge(
                                text = model.badge,
                                color = if (model == CloneBackend.COLAB_ULTRA) AwazColors.Emerald else AwazColors.AccentPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(model.subtitle, fontSize = 12.sp, color = AwazColors.TextSecondary)
                    }
                    if (isSelected) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = AwazColors.AccentPrimary)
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
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) accentColor.copy(alpha = 0.12f) else AwazColors.CanvasLight,
        border = BorderStroke(1.dp, if (selected) accentColor else AwazColors.BorderLight)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) accentColor else AwazColors.TextSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp
            )
        }
    }
}
