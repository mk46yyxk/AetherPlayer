package com.aether.player.feature.browser

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aether.player.core.datastore.UserPreferencesDataSource
import com.aether.player.core.domain.repository.MediaSourceRepository
import com.aether.player.core.domain.util.ExternalMediaParser
import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceConfig
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.model.MediaType
import com.aether.player.core.model.PlayableMedia
import com.aether.player.core.playerapi.MediaDataSourceRegistry
import com.aether.player.core.playerapi.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.net.URLEncoder
import javax.inject.Inject

data class BrowserBreadcrumb(
    val uri: String,
    val title: String,
)

data class BrowserUiState(
    val savedSources: List<MediaSourceConfig> = emptyList(),
    val registeredPluginNames: List<String> = emptyList(),
    val breadcrumbs: List<BrowserBreadcrumb> = emptyList(),
    val entries: List<BrowseEntry> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val isAtRootDashboard: Boolean get() = breadcrumbs.isEmpty()
    val currentTitle: String get() = breadcrumbs.lastOrNull()?.title ?: "媒体源"
}

@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val sourceRepository: MediaSourceRepository,
    private val dataSourceRegistry: MediaDataSourceRegistry,
    private val playbackController: PlaybackController,
    private val preferencesDataSource: UserPreferencesDataSource,
) : ViewModel() {

    private val breadcrumbsFlow = MutableStateFlow<List<BrowserBreadcrumb>>(emptyList())
    private val entriesFlow = MutableStateFlow<List<BrowseEntry>>(emptyList())
    private val loadingFlow = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<BrowserUiState> = combine(
        sourceRepository.observeSources(),
        breadcrumbsFlow,
        entriesFlow,
        loadingFlow,
        errorFlow,
    ) { sources, crumbs, entries, loading, error ->
        BrowserUiState(
            savedSources = sources.filter { !it.isExcluded },
            registeredPluginNames = dataSourceRegistry.allPlugins().map { it.displayName },
            breadcrumbs = crumbs,
            entries = entries,
            isLoading = loading,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserUiState(),
    )

    fun openLocalStorageRoot() {
        val rootPath = Environment.getExternalStorageDirectory().absolutePath
        openDirectory("file://$rootPath", "内部存储")
    }

    fun openSource(source: MediaSourceConfig) {
        openDirectory(source.rootUri, source.name)
    }

    fun openDirectory(uri: String, title: String) {
        viewModelScope.launch {
            loadingFlow.value = true
            errorFlow.value = null
            val plugin = dataSourceRegistry.findPluginForUri(uri)
            if (plugin == null) {
                errorFlow.value = "未找到可处理该协议的数据源插件：$uri"
                loadingFlow.value = false
                return@launch
            }
            val list = runCatching { plugin.listDirectory(uri) }
                .onFailure { errorFlow.value = it.localizedMessage ?: "目录读取失败" }
                .getOrDefault(emptyList())

            breadcrumbsFlow.value = breadcrumbsFlow.value + BrowserBreadcrumb(uri, title)
            entriesFlow.value = list
            loadingFlow.value = false
        }
    }

    fun navigateUp() {
        val current = breadcrumbsFlow.value
        if (current.size <= 1) {
            breadcrumbsFlow.value = emptyList()
            entriesFlow.value = emptyList()
            errorFlow.value = null
            return
        }
        val parentTrail = current.dropLast(1)
        val parent = parentTrail.last()
        viewModelScope.launch {
            loadingFlow.value = true
            errorFlow.value = null
            val plugin = dataSourceRegistry.findPluginForUri(parent.uri)
            val list = if (plugin != null) {
                runCatching { plugin.listDirectory(parent.uri) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            breadcrumbsFlow.value = parentTrail
            entriesFlow.value = list
            loadingFlow.value = false
        }
    }

    fun refreshCurrentDirectory() {
        val current = breadcrumbsFlow.value.lastOrNull() ?: return
        viewModelScope.launch {
            loadingFlow.value = true
            errorFlow.value = null
            val plugin = dataSourceRegistry.findPluginForUri(current.uri)
            if (plugin != null) {
                entriesFlow.value = runCatching { plugin.listDirectory(current.uri) }
                    .onFailure { errorFlow.value = it.localizedMessage }
                    .getOrDefault(emptyList())
            }
            loadingFlow.value = false
        }
    }

    fun addSafTreeSource(name: String, treeUri: String) {
        viewModelScope.launch {
            sourceRepository.upsertSource(
                MediaSourceConfig(
                    name = name.ifBlank { "外置目录" },
                    type = MediaSourceType.SAF_TREE,
                    rootUri = treeUri,
                ),
            )
        }
    }

    fun addSmbSource(
        name: String,
        host: String,
        share: String,
        username: String,
        password: String,
    ) {
        val cleanHost = host.trim()
        val cleanShare = share.trim().trim('/')
        if (cleanHost.isBlank() || cleanShare.isBlank()) return
        val creds = if (username.isNotBlank()) {
            val u = URLEncoder.encode(username.trim(), "UTF-8")
            val p = if (password.isNotBlank()) ":${URLEncoder.encode(password, "UTF-8")}" else ""
            "$u$p@"
        } else {
            ""
        }
        val uri = "smb://$creds$cleanHost/$cleanShare/"
        viewModelScope.launch {
            sourceRepository.upsertSource(
                MediaSourceConfig(
                    name = name.trim().ifBlank { "$cleanHost / $cleanShare" },
                    type = MediaSourceType.SMB,
                    rootUri = uri,
                ),
            )
        }
    }

    fun addWebDavSource(
        name: String,
        url: String,
        username: String,
        password: String,
    ) {
        val rawUrl = url.trim().let {
            if (!it.contains("://")) "https://$it" else it
        }
        val finalUrl = if (username.isNotBlank() && !rawUrl.substringAfter("://").contains("@")) {
            val scheme = rawUrl.substringBefore("://")
            val rest = rawUrl.substringAfter("://")
            val u = URLEncoder.encode(username.trim(), "UTF-8")
            val p = if (password.isNotBlank()) ":${URLEncoder.encode(password, "UTF-8")}" else ""
            "$scheme://$u$p@$rest"
        } else {
            rawUrl
        }
        viewModelScope.launch {
            sourceRepository.upsertSource(
                MediaSourceConfig(
                    name = name.trim().ifBlank { "WebDAV 网盘" },
                    type = MediaSourceType.WEBDAV,
                    rootUri = finalUrl,
                ),
            )
        }
    }

    fun deleteSource(id: Long) {
        viewModelScope.launch { sourceRepository.deleteSource(id) }
    }

    fun playEntry(
        entry: BrowseEntry,
        onReadyToOpenPlayer: (MediaType) -> Unit,
    ) {
        viewModelScope.launch {
            loadingFlow.value = true
            errorFlow.value = null
            val plugin = dataSourceRegistry.findPluginForUri(entry.uri)
            val resolvedUri = if (plugin != null) {
                runCatching { plugin.resolvePlayableUri(entry.uri) }.getOrDefault(entry.uri)
            } else {
                entry.uri
            }
            val parsed = ExternalMediaParser.parse(
                uri = resolvedUri,
                mimeType = entry.mimeType,
                displayName = entry.name,
            )
            val media = PlayableMedia.External(
                id = parsed.id,
                uri = resolvedUri,
                title = entry.name,
                mediaType = entry.mediaType ?: parsed.mediaType,
                mimeType = entry.mimeType,
            )
            val prefs = preferencesDataSource.preferences.first()
            playbackController.playMedia(media = media, preferredDecoder = prefs.decoderMode)
            loadingFlow.value = false
            onReadyToOpenPlayer(media.mediaType)
        }
    }

    fun playDirectStreamUrl(
        rawUrl: String,
        onReadyToOpenPlayer: (MediaType) -> Unit,
    ) {
        val url = rawUrl.trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            val parsed = ExternalMediaParser.parse(uri = url)
            val prefs = preferencesDataSource.preferences.first()
            playbackController.playMedia(media = parsed, preferredDecoder = prefs.decoderMode)
            onReadyToOpenPlayer(parsed.mediaType)
        }
    }
}
