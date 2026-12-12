package com.civiluma.aparatdownloader.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civiluma.aparatdownloader.R
import com.civiluma.aparatdownloader.engine.PlaylistQueueManager
import com.civiluma.aparatdownloader.extraction.AparatExtractor
import com.civiluma.aparatdownloader.model.AppLanguage
import com.civiluma.aparatdownloader.model.AppSettings
import com.civiluma.aparatdownloader.model.DownloadStatus
import com.civiluma.aparatdownloader.model.DownloadTaskItem
import com.civiluma.aparatdownloader.model.PlaylistMetadata
import com.civiluma.aparatdownloader.model.UrlKind
import com.civiluma.aparatdownloader.model.VideoMetadata
import com.civiluma.aparatdownloader.parsing.AparatUrlParser
import com.civiluma.aparatdownloader.ui.theme.LocalSoftwareMePalette
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun MainScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onPickFolder: () -> Unit,
    extractor: AparatExtractor,
    queueManager: PlaylistQueueManager
) {
    val palette = LocalSoftwareMePalette.current
    val strings = getStrings(settings.language)
    val layoutDir = if (settings.language == AppLanguage.FA) LayoutDirection.Rtl else LayoutDirection.Ltr
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var urlInput by remember { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var analyzeError by remember { mutableStateOf("") }
    var analyzedVideo by remember { mutableStateOf<VideoMetadata?>(null) }
    var analyzedPlaylist by remember { mutableStateOf<PlaylistMetadata?>(null) }
    var selectedQuality by remember(settings.defaultQuality) { mutableStateOf(settings.defaultQuality) }
    val playlistSelection = remember { mutableStateMapOf<String, Boolean>() }

    var showSettings by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    val tasks by queueManager.tasks.collectAsState()
    val fallbackPrompt by queueManager.fallbackPrompt.collectAsState()

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun analyzeUrl() {
        val parsed = AparatUrlParser.parse(urlInput)
        if (parsed.kind == UrlKind.UNKNOWN) {
            analyzeError = strings.invalidUrlError
            analyzedVideo = null
            analyzedPlaylist = null
            return
        }
        analyzeError = ""
        isAnalyzing = true
        analyzedVideo = null
        analyzedPlaylist = null
        playlistSelection.clear()

        scope.launch {
            try {
                when (parsed.kind) {
                    UrlKind.PLAYLIST -> {
                        val pid = parsed.playlistId ?: throw IllegalStateException("Missing playlist ID")
                        val pl = extractor.fetchPlaylistMetadata(pid)
                        if (pl.items.isEmpty()) {
                            analyzeError = strings.noVideoFoundError
                        } else {
                            analyzedPlaylist = pl
                            pl.items.forEach { playlistSelection[it.videoHash] = true }
                        }
                    }

                    UrlKind.VIDEO -> {
                        val vHash = parsed.videoHash ?: throw IllegalStateException("Missing video hash")
                        val vm = extractor.fetchVideoMetadata(vHash, probeSizes = true)
                        if (vm.qualities.isEmpty()) {
                            analyzeError = strings.noVideoFoundError
                        } else {
                            analyzedVideo = vm
                            val (best, _) = AparatExtractor.selectBestQuality(vm.qualities, selectedQuality)
                            if (best != null) {
                                selectedQuality = best.profile
                            }
                        }
                    }

                    UrlKind.UNKNOWN -> Unit
                }
            } catch (t: Throwable) {
                analyzeError = t.message ?: strings.noVideoFoundError
            } finally {
                isAnalyzing = false
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            currentSettings = settings,
            strings = strings,
            onPickFolder = onPickFolder,
            onSave = { updated ->
                onUpdateSettings(updated)
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }

    fallbackPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { queueManager.respondToFallbackPrompt(false) },
            containerColor = palette.card,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textPrimary,
            title = { Text(strings.fallbackTitle, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${prompt.videoTitle}\n" +
                        "Requested: ${prompt.requestedQuality} → Fallback: ${prompt.fallbackQuality.profile}\n" +
                        "Remaining playlist items: ${prompt.remainingCount}"
                )
            },
            confirmButton = {
                Button(
                    onClick = { queueManager.respondToFallbackPrompt(true) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primaryBtnBg,
                        contentColor = palette.primaryBtnText
                    )
                ) {
                    Text(strings.fallbackAcceptAll)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { queueManager.respondToFallbackPrompt(false) },
                    border = BorderStroke(1.dp, palette.strongBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.secondaryBtnBg,
                        contentColor = palette.secondaryBtnText
                    )
                ) {
                    Text(strings.fallbackSkip)
                }
            }
        )
    }

    Scaffold(
        containerColor = palette.canvas,
        topBar = {
            // Fixed LTR 64.dp Top Bar (NO font/size controls here)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Surface(
                    color = palette.topBarBg,
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_app_logo),
                                contentDescription = "Logo",
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = strings.appTitle,
                                color = palette.topBarText,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val nextLang = if (settings.language == AppLanguage.FA) AppLanguage.EN else AppLanguage.FA
                                    onUpdateSettings(settings.copy(language = nextLang))
                                },
                                border = BorderStroke(1.dp, palette.accent),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = palette.topBarBg,
                                    contentColor = palette.accent
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(if (settings.language == AppLanguage.FA) "EN" else "FA", fontSize = 11.sp)
                            }

                            OutlinedButton(
                                onClick = { onUpdateSettings(settings.copy(isDarkTheme = !settings.isDarkTheme)) },
                                border = BorderStroke(1.dp, palette.accent),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = palette.topBarBg,
                                    contentColor = palette.topBarText
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(if (settings.isDarkTheme) "☀" else "☾", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = { showSettings = true },
                                border = BorderStroke(1.dp, palette.accent),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = palette.topBarBg,
                                    contentColor = palette.topBarText
                                ),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("⚙", fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            // Fixed LTR Footer
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Surface(
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_telegram),
                            contentDescription = "Telegram",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "@Alirezazxi",
                            color = palette.accentDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { openUrl("https://t.me/Alirezazxi") }
                        )
                        Text("  |  ", color = palette.textMuted, fontSize = 12.sp)
                        Text(
                            text = "@CivilUMA",
                            color = palette.accentDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable { openUrl("https://t.me/CivilUMA") }
                        )
                        Text("  |  ", color = palette.textMuted, fontSize = 12.sp)
                        Text(
                            text = "About Us",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { showAbout = true }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // URL Input Card
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                placeholder = { Text(strings.urlHint, color = palette.textMuted) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.inputBg,
                                    unfocusedContainerColor = palette.inputBg,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary,
                                    focusedBorderColor = palette.accent,
                                    unfocusedBorderColor = palette.border
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.getText()?.text?.let { urlInput = it.trim() }
                                    },
                                    border = BorderStroke(1.dp, palette.strongBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = palette.secondaryBtnBg,
                                        contentColor = palette.secondaryBtnText
                                    )
                                ) {
                                    Text(strings.paste)
                                }

                                OutlinedButton(
                                    onClick = {
                                        urlInput = ""
                                        analyzeError = ""
                                        analyzedVideo = null
                                        analyzedPlaylist = null
                                    },
                                    border = BorderStroke(1.dp, palette.strongBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = palette.secondaryBtnBg,
                                        contentColor = palette.secondaryBtnText
                                    )
                                ) {
                                    Text(strings.clear)
                                }

                                Button(
                                    onClick = { analyzeUrl() },
                                    enabled = !isAnalyzing && urlInput.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.primaryBtnBg,
                                        contentColor = palette.primaryBtnText,
                                        disabledContainerColor = palette.disabledBtnBg,
                                        disabledContentColor = palette.disabledBtnText
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(if (isAnalyzing) strings.analyzing else strings.analyze)
                                }
                            }

                            Text(
                                text = "${strings.destinationLabel} ${settings.customFolderDisplayName}",
                                color = palette.textMuted,
                                fontSize = 12.sp
                            )

                            if (analyzeError.isNotBlank()) {
                                Text(
                                    text = analyzeError,
                                    color = palette.error,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Analyzed Single Video Card
                analyzedVideo?.let { vm ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(vm.title, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                if (vm.author.isNotBlank()) {
                                    Text("${strings.authorPrefix} ${vm.author}", color = palette.textMuted, fontSize = 12.sp)
                                }
                                Text(
                                    "${strings.videoDurationPrefix} ${formatDuration(vm.durationSeconds)}",
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )

                                Text(strings.availableQualities, fontWeight = FontWeight.Bold, color = palette.textPrimary, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    vm.qualities.take(4).forEach { q ->
                                        val isSel = selectedQuality == q.profile
                                        val sizeLabel = q.estimatedBytes?.let { " (${formatBytes(it)})" } ?: ""
                                        Button(
                                            onClick = { selectedQuality = q.profile },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSel) palette.primaryBtnBg else palette.secondaryBtnBg,
                                                contentColor = if (isSel) palette.primaryBtnText else palette.secondaryBtnText
                                            ),
                                            border = BorderStroke(1.dp, if (isSel) palette.accent else palette.border),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("${q.profile}$sizeLabel", fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        val task = DownloadTaskItem(
                                            id = UUID.randomUUID().toString(),
                                            index = 1,
                                            videoHash = vm.videoHash,
                                            title = vm.title,
                                            durationSeconds = vm.durationSeconds,
                                            preferredQuality = selectedQuality,
                                            availableQualities = vm.qualities,
                                            isPlaylistItem = false
                                        )
                                        queueManager.setQueue(listOf(task))
                                        queueManager.startQueue(settings)
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.primaryBtnBg,
                                        contentColor = palette.primaryBtnText
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.downloadVideo)
                                }
                            }
                        }
                    }
                }

                // Analyzed Playlist Card
                analyzedPlaylist?.let { pl ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "${strings.playlistTitlePrefix} ${pl.title} (${pl.items.size})",
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { pl.items.forEach { playlistSelection[it.videoHash] = true } },
                                        border = BorderStroke(1.dp, palette.strongBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        )
                                    ) {
                                        Text(strings.selectAll, fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { pl.items.forEach { playlistSelection[it.videoHash] = false } },
                                        border = BorderStroke(1.dp, palette.strongBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        )
                                    ) {
                                        Text(strings.deselectAll, fontSize = 12.sp)
                                    }
                                }

                                // Preferred quality picker for playlist
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("1080p", "720p", "480p", "360p").forEach { q ->
                                        val isSel = selectedQuality == q
                                        Button(
                                            onClick = { selectedQuality = q },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (isSel) palette.primaryBtnBg else palette.secondaryBtnBg,
                                                contentColor = if (isSel) palette.primaryBtnText else palette.secondaryBtnText
                                            ),
                                            border = BorderStroke(1.dp, if (isSel) palette.accent else palette.border),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(q, fontSize = 11.sp)
                                        }
                                    }
                                }

                                pl.items.forEach { item ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                playlistSelection[item.videoHash] = !(playlistSelection[item.videoHash] ?: false)
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Checkbox(
                                            checked = playlistSelection[item.videoHash] == true,
                                            onCheckedChange = { checked -> playlistSelection[item.videoHash] = checked },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = palette.accent,
                                                uncheckedColor = palette.textMuted,
                                                checkmarkColor = palette.primaryBtnText
                                            )
                                        )
                                        Text(
                                            text = "${item.index}. ${item.title} (${formatDuration(item.durationSeconds)})",
                                            color = palette.textPrimary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                val selectedCount = pl.items.count { playlistSelection[it.videoHash] == true }
                                Button(
                                    onClick = {
                                        val subdir = if (settings.createPlaylistSubfolder) pl.title else ""
                                        val queueItems = pl.items
                                            .filter { playlistSelection[it.videoHash] == true }
                                            .map { item ->
                                                DownloadTaskItem(
                                                    id = UUID.randomUUID().toString(),
                                                    index = item.index,
                                                    videoHash = item.videoHash,
                                                    title = "${String.format("%02d", item.index)} - ${item.title}",
                                                    durationSeconds = item.durationSeconds,
                                                    preferredQuality = selectedQuality,
                                                    destinationRelativeSubdir = subdir,
                                                    isPlaylistItem = true,
                                                    playlistId = pl.playlistId,
                                                    playlistTitle = pl.title
                                                )
                                            }
                                        queueManager.setQueue(queueItems)
                                        queueManager.startQueue(settings)
                                    },
                                    enabled = selectedCount > 0,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.primaryBtnBg,
                                        contentColor = palette.primaryBtnText,
                                        disabledContainerColor = palette.disabledBtnBg,
                                        disabledContentColor = palette.disabledBtnText
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${strings.downloadSelected} ($selectedCount)")
                                }
                            }
                        }
                    }
                }

                // Queue Header + Overall Controls
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(strings.queueHeader, fontWeight = FontWeight.Bold, color = palette.textPrimary)

                            if (tasks.isNotEmpty()) {
                                val completedCount = tasks.count { it.status == DownloadStatus.COMPLETED }
                                val totalCount = tasks.size
                                val overallFraction = if (totalCount > 0) completedCount.toFloat() / totalCount.toFloat() else 0f

                                Text(
                                    text = "${strings.overallProgress}: $completedCount / $totalCount",
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                                LinearProgressIndicator(
                                    progress = { overallFraction },
                                    color = palette.accent,
                                    trackColor = palette.border,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { queueManager.pauseQueue() },
                                        border = BorderStroke(1.dp, palette.strongBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.pauseAll, fontSize = 11.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { queueManager.resumeQueue(settings) },
                                        border = BorderStroke(1.dp, palette.strongBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.resumeAll, fontSize = 11.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { queueManager.retryFailedOnly(settings) },
                                        border = BorderStroke(1.dp, palette.strongBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.retryFailed, fontSize = 11.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { queueManager.cancelAll() },
                                        border = BorderStroke(1.dp, palette.error),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.error
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(strings.cancelAll, fontSize = 11.sp, maxLines = 1)
                                    }
                                }
                            } else {
                                Text(strings.noItemsInQueue, color = palette.textMuted, fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Individual Queue Items
                items(tasks, key = { it.id }) { task ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = task.title,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = taskStatusLabel(task.status, strings),
                                    color = when (task.status) {
                                        DownloadStatus.COMPLETED -> palette.success
                                        DownloadStatus.FAILED -> palette.error
                                        DownloadStatus.PAUSED -> palette.warning
                                        else -> palette.accentDark
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            LinearProgressIndicator(
                                progress = { task.progressFraction },
                                color = palette.accent,
                                trackColor = palette.border,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                            )

                            val sizeStr = if (task.totalBytes > 0L) {
                                "${formatBytes(task.downloadedBytes)} / ${formatBytes(task.totalBytes)} (${task.progressPercent}%)"
                            } else {
                                formatBytes(task.downloadedBytes)
                            }
                            val speedStr = if (task.speedBytesPerSec > 0L) {
                                " • ${formatBytes(task.speedBytesPerSec)}/s"
                            } else ""
                            val etaStr = if (task.etaSeconds > 0L) {
                                " • ETA ${formatDuration(task.etaSeconds.toInt())}"
                            } else ""

                            Text(
                                text = "${task.selectedQuality.ifBlank { task.preferredQuality }} • $sizeStr$speedStr$etaStr",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )

                            if (task.errorMessage.isNotBlank()) {
                                Text(
                                    text = task.errorMessage,
                                    color = palette.error,
                                    fontSize = 11.sp
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                                    OutlinedButton(
                                        onClick = { queueManager.pauseItem(task.id) },
                                        border = BorderStroke(1.dp, palette.strongBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        )
                                    ) {
                                        Text(strings.pause, fontSize = 11.sp)
                                    }
                                }
                                if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
                                    OutlinedButton(
                                        onClick = { queueManager.resumeItem(task.id, settings) },
                                        border = BorderStroke(1.dp, palette.accent),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.secondaryBtnText
                                        )
                                    ) {
                                        Text(strings.resume, fontSize = 11.sp)
                                    }
                                }
                                if (task.status != DownloadStatus.COMPLETED && task.status != DownloadStatus.CANCELED) {
                                    OutlinedButton(
                                        onClick = { queueManager.cancelItem(task.id) },
                                        border = BorderStroke(1.dp, palette.error),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = palette.secondaryBtnBg,
                                            contentColor = palette.error
                                        )
                                    ) {
                                        Text(strings.cancel, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun taskStatusLabel(status: DownloadStatus, s: UiStrings): String = when (status) {
    DownloadStatus.QUEUED -> s.statusQueued
    DownloadStatus.ANALYZING -> s.statusAnalyzing
    DownloadStatus.DOWNLOADING -> s.statusDownloading
    DownloadStatus.PAUSED -> s.statusPaused
    DownloadStatus.COMPLETED -> s.statusCompleted
    DownloadStatus.FAILED -> s.statusFailed
    DownloadStatus.CANCELED -> s.statusCanceled
    DownloadStatus.SKIPPED -> s.statusSkipped
}

private fun formatDuration(totalSec: Int): String {
    if (totalSec <= 0) return "00:00"
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}
