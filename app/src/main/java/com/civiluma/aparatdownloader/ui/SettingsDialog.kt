package com.civiluma.aparatdownloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.civiluma.aparatdownloader.model.AppFontChoice
import com.civiluma.aparatdownloader.model.AppSettings
import com.civiluma.aparatdownloader.model.CollisionPolicy
import com.civiluma.aparatdownloader.ui.theme.LocalSoftwareMePalette
import kotlin.math.roundToInt

@Composable
fun SettingsDialog(
    currentSettings: AppSettings,
    strings: UiStrings,
    onPickFolder: () -> Unit,
    onSave: (AppSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSoftwareMePalette.current
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }
    var retriesText by remember(currentSettings) { mutableStateOf(currentSettings.maxRetries.toString()) }
    var delayText by remember(currentSettings) { mutableStateOf(currentSettings.retryDelaySeconds.toString()) }
    var timeoutText by remember(currentSettings) { mutableStateOf(currentSettings.timeoutSeconds.toString()) }
    var speedText by remember(currentSettings) { mutableStateOf(currentSettings.speedLimitKbps.toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.accent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.settingsTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.textPrimary
                )

                HorizontalDivider(color = palette.border)

                // Destination folder
                Text(
                    text = "${strings.destinationLabel} ${draft.customFolderDisplayName}",
                    fontSize = 13.sp,
                    color = palette.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onPickFolder,
                        border = BorderStroke(1.dp, palette.strongBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = palette.secondaryBtnBg,
                            contentColor = palette.secondaryBtnText
                        )
                    ) {
                        Text(strings.chooseFolder, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            draft = draft.copy(
                                customTreeUri = null,
                                customFolderDisplayName = "Downloads/AparatDownloader"
                            )
                        },
                        border = BorderStroke(1.dp, palette.strongBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = palette.secondaryBtnBg,
                            contentColor = palette.secondaryBtnText
                        )
                    ) {
                        Text(strings.resetDefaultFolder, fontSize = 12.sp)
                    }
                }

                // Font choice (ONLY in Settings)
                Text(strings.fontFamilyLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        AppFontChoice.GOHAR to "Gohar",
                        AppFontChoice.IRAN_NASTALIQ to "IranNastaliq",
                        AppFontChoice.CLASSIC_SERIF to "Serif"
                    ).forEach { (choice, label) ->
                        val selected = draft.fontChoice == choice
                        Button(
                            onClick = { draft = draft.copy(fontChoice = choice) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) palette.primaryBtnBg else palette.secondaryBtnBg,
                                contentColor = if (selected) palette.primaryBtnText else palette.secondaryBtnText
                            ),
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                // Text Size slider (ONLY in Settings)
                Text(
                    text = "${strings.textSizeLabel}: ${draft.textSizeSp.roundToInt()} sp",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = palette.textPrimary
                )
                Slider(
                    value = draft.textSizeSp,
                    onValueChange = { draft = draft.copy(textSizeSp = it.roundToInt().toFloat()) },
                    valueRange = 12f..20f,
                    steps = 7,
                    colors = SliderDefaults.colors(
                        thumbColor = palette.accent,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = palette.border
                    )
                )

                // Preferred quality
                Text(strings.preferredQuality, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1080p", "720p", "480p", "360p").forEach { q ->
                        val selected = draft.defaultQuality == q
                        Button(
                            onClick = { draft = draft.copy(defaultQuality = q) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) palette.primaryBtnBg else palette.secondaryBtnBg,
                                contentColor = if (selected) palette.primaryBtnText else palette.secondaryBtnText
                            ),
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(q, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                // Numeric fields
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.inputBg,
                    unfocusedContainerColor = palette.inputBg,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.border,
                    focusedLabelColor = palette.accent,
                    unfocusedLabelColor = palette.textMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retriesText,
                        onValueChange = { retriesText = it.filter(Char::isDigit) },
                        label = { Text(strings.maxRetriesLabel, fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = delayText,
                        onValueChange = { delayText = it.filter(Char::isDigit) },
                        label = { Text(strings.retryDelayLabel, fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = timeoutText,
                        onValueChange = { timeoutText = it.filter(Char::isDigit) },
                        label = { Text(strings.timeoutLabel, fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { speedText = it.filter(Char::isDigit) },
                        label = { Text(strings.speedLimitLabel, fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Collision policy
                Text(strings.collisionPolicyLabel, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = palette.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CollisionPolicy.AUTO_RENAME to "Rename",
                        CollisionPolicy.OVERWRITE to "Overwrite",
                        CollisionPolicy.SKIP to "Skip"
                    ).forEach { (policy, label) ->
                        val selected = draft.collisionPolicy == policy
                        Button(
                            onClick = { draft = draft.copy(collisionPolicy = policy) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) palette.primaryBtnBg else palette.secondaryBtnBg,
                                contentColor = if (selected) palette.primaryBtnText else palette.secondaryBtnText
                            ),
                            border = BorderStroke(1.dp, if (selected) palette.accent else palette.border),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                // Playlist subfolder switch
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.playlistSubfolderLabel,
                        fontSize = 13.sp,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = draft.createPlaylistSubfolder,
                        onCheckedChange = { draft = draft.copy(createPlaylistSubfolder = it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.primaryBtnText,
                            checkedTrackColor = palette.accent,
                            uncheckedThumbColor = palette.textMuted,
                            uncheckedTrackColor = palette.inputBg
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, palette.strongBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = palette.secondaryBtnBg,
                            contentColor = palette.secondaryBtnText
                        ),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(strings.close)
                    }
                    Button(
                        onClick = {
                            val updated = draft.copy(
                                maxRetries = retriesText.toIntOrNull()?.coerceIn(0, 10) ?: draft.maxRetries,
                                retryDelaySeconds = delayText.toIntOrNull()?.coerceIn(1, 30) ?: draft.retryDelaySeconds,
                                timeoutSeconds = timeoutText.toIntOrNull()?.coerceIn(10, 120) ?: draft.timeoutSeconds,
                                speedLimitKbps = speedText.toIntOrNull()?.coerceAtLeast(0) ?: draft.speedLimitKbps
                            )
                            onSave(updated)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primaryBtnBg,
                            contentColor = palette.primaryBtnText
                        )
                    ) {
                        Text(strings.saveSettings)
                    }
                }
            }
        }
    }
}
