package com.civiluma.aparatdownloader

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import com.civiluma.aparatdownloader.data.SettingsStore
import com.civiluma.aparatdownloader.engine.PlaylistQueueManager
import com.civiluma.aparatdownloader.engine.ResumableDownloadEngine
import com.civiluma.aparatdownloader.extraction.AparatExtractor
import com.civiluma.aparatdownloader.model.AppSettings
import com.civiluma.aparatdownloader.ui.MainScreen
import com.civiluma.aparatdownloader.ui.theme.SoftwareMeTheme

class MainActivity : ComponentActivity() {
    private lateinit var settingsStore: SettingsStore
    private lateinit var extractor: AparatExtractor
    private lateinit var downloadEngine: ResumableDownloadEngine
    private lateinit var queueManager: PlaylistQueueManager

    private var currentSettings by mutableStateOf(AppSettings())

    private val folderPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val displayName = DocumentFile.fromTreeUri(this, uri)?.name ?: uri.lastPathSegment ?: "Selected Folder"
            val updated = currentSettings.copy(
                customTreeUri = uri.toString(),
                customFolderDisplayName = displayName
            )
            currentSettings = updated
            settingsStore.save(updated)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settingsStore = SettingsStore(this)
        currentSettings = settingsStore.load()

        extractor = AparatExtractor(timeoutMs = currentSettings.timeoutSeconds * 1000)
        downloadEngine = ResumableDownloadEngine(this)
        queueManager = PlaylistQueueManager(extractor, downloadEngine, lifecycleScope)

        setContent {
            SoftwareMeTheme(
                isDark = currentSettings.isDarkTheme,
                fontChoice = currentSettings.fontChoice,
                baseTextSizeSp = currentSettings.textSizeSp
            ) {
                MainScreen(
                    settings = currentSettings,
                    onUpdateSettings = { updated ->
                        currentSettings = updated
                        settingsStore.save(updated)
                    },
                    onPickFolder = { folderPickerLauncher.launch(null) },
                    extractor = extractor,
                    queueManager = queueManager
                )
            }
        }
    }
}
