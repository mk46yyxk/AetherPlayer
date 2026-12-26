package com.aether.player.feature.browser

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherAdaptiveCard
import com.aether.player.core.designsystem.component.AetherAlertDialog
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.QualityBadge
import com.aether.player.core.designsystem.component.aetherPressScale
import com.aether.player.core.designsystem.component.liquidGlassSurface
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.LocalFloatingChromeInsets
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.BrowseEntry
import com.aether.player.core.model.MediaSourceConfig
import com.aether.player.core.model.MediaSourceType
import com.aether.player.core.model.MediaType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserScreen(
    onOpenAudioPlayer: () -> Unit,
    onOpenVideoPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BrowserViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAddSmbDialog by remember { mutableStateOf(false) }
    var showAddWebDavDialog by remember { mutableStateOf(false) }
    var showDirectUrlDialog by remember { mutableStateOf(false) }

    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val label = uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
            ?.ifBlank { "外置目录" } ?: "外置目录"
        viewModel.addSafTreeSource(label, uri.toString())
    }

    fun routePlayer(type: MediaType) {
        if (type == MediaType.VIDEO) onOpenVideoPlayer() else onOpenAudioPlayer()
    }

    val isGlass = isLiquidGlassStyle
    val chromeInsets = LocalFloatingChromeInsets.current
    val listBottomPadding = chromeInsets.calculateBottomPadding() + 18.dp

    Column(modifier = modifier.fillMaxSize()) {
        if (state.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = chromeInsets.calculateTopPadding()),
            )
        }

        state.errorMessage?.let { err ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = chromeInsets.calculateTopPadding() + 6.dp, bottom = 6.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (state.isAtRootDashboard) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp + chromeInsets.calculateTopPadding(),
                    bottom = listBottomPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text("已挂载数据源插件", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.registeredPluginNames.forEach { pluginName ->
                            QualityBadge(text = pluginName)
                        }
                    }
                }

                item {
                    SourceActionCard(
                        icon = Icons.Rounded.PhoneAndroid,
                        title = "设备内部存储",
                        subtitle = "浏览本机全目录音频、视频与外挂字幕文件",
                        onClick = viewModel::openLocalStorageRoot,
                    )
                }

                item {
                    if (isGlass) {
                        // Spatial 2x2 Liquid Glass Quick-Action Tiles
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GlassQuickActionTile(
                                icon = Icons.Rounded.SdStorage,
                                title = "挂载 SAF",
                                subtitle = "外置 SD / U 盘目录",
                                onClick = { safTreeLauncher.launch(null) },
                                modifier = Modifier.weight(1f),
                            )
                            GlassQuickActionTile(
                                icon = Icons.Rounded.Dns,
                                title = "添加 SMB",
                                subtitle = "局域网 NAS 共享",
                                onClick = { showAddSmbDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GlassQuickActionTile(
                                icon = Icons.Rounded.Cloud,
                                title = "添加 WebDAV",
                                subtitle = "私有网盘与远程库",
                                onClick = { showAddWebDavDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                            GlassQuickActionTile(
                                icon = Icons.Rounded.Link,
                                title = "流媒体直连",
                                subtitle = "HLS / DASH / HTTP",
                                onClick = { showDirectUrlDialog = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { safTreeLauncher.launch(null) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.SdStorage, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("挂载 SAF")
                            }
                            OutlinedButton(
                                onClick = { showAddSmbDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("添加 SMB")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showAddWebDavDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Cloud, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("添加 WebDAV")
                            }
                            OutlinedButton(
                                onClick = { showDirectUrlDialog = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("流媒体直连")
                            }
                        }
                    }
                }

                if (state.savedSources.isNotEmpty()) {
                    item {
                        Text(
                            text = "已保存的网络与外置媒体源 (${state.savedSources.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(state.savedSources, key = { it.id }) { source ->
                        SavedSourceRow(
                            source = source,
                            onClick = { viewModel.openSource(source) },
                            onDelete = { viewModel.deleteSource(source.id) },
                        )
                    }
                }
            }
        } else {
            // Directory Browser Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (isGlass) 14.dp else 8.dp,
                        end = if (isGlass) 14.dp else 8.dp,
                        top = chromeInsets.calculateTopPadding() + 4.dp,
                        bottom = 4.dp,
                    )
                    .then(
                        if (isGlass) {
                            Modifier
                                .liquidGlassSurface(
                                    shape = RoundedCornerShape(24.dp),
                                    intensity = AetherGlassIntensity.REGULAR,
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AetherGlassIconButton(
                    onClick = viewModel::navigateUp,
                    intensity = AetherGlassIntensity.SUBTLE,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回上级")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = state.currentTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AetherGlassIconButton(
                    onClick = viewModel::refreshCurrentDirectory,
                    intensity = AetherGlassIntensity.SUBTLE,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新目录")
                }
            }

            if (state.entries.isEmpty() && !state.isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("当前目录为空或无读取权限", style = MaterialTheme.typography.bodyLarge)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (isGlass) 14.dp else 0.dp,
                        end = if (isGlass) 14.dp else 0.dp,
                        top = if (isGlass) 6.dp else 0.dp,
                        bottom = listBottomPadding,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (isGlass) 8.dp else 0.dp),
                ) {
                    items(state.entries, key = { it.uri }) { entry ->
                        BrowseEntryRow(
                            entry = entry,
                            onClick = {
                                if (entry.isDirectory) {
                                    viewModel.openDirectory(entry.uri, entry.name)
                                } else if (entry.mediaType != null) {
                                    viewModel.playEntry(entry, ::routePlayer)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showAddSmbDialog) {
        AddSmbSourceDialog(
            onDismiss = { showAddSmbDialog = false },
            onAdd = { name, host, share, user, pass ->
                viewModel.addSmbSource(name, host, share, user, pass)
                showAddSmbDialog = false
            },
        )
    }

    if (showAddWebDavDialog) {
        AddWebDavSourceDialog(
            onDismiss = { showAddWebDavDialog = false },
            onAdd = { name, url, user, pass ->
                viewModel.addWebDavSource(name, url, user, pass)
                showAddWebDavDialog = false
            },
        )
    }

    if (showDirectUrlDialog) {
        DirectStreamUrlDialog(
            onDismiss = { showDirectUrlDialog = false },
            onPlay = { url ->
                showDirectUrlDialog = false
                viewModel.playDirectStreamUrl(url, ::routePlayer)
            },
        )
    }
}

@Composable
private fun GlassQuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .liquidGlassSurface(
                shape = RoundedCornerShape(24.dp),
                intensity = AetherGlassIntensity.REGULAR,
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .liquidGlassSurface(
                    shape = CircleShape,
                    intensity = AetherGlassIntensity.PROMINENT,
                    tintColor = MaterialTheme.colorScheme.primary,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SourceActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    AetherAdaptiveCard(
        modifier = Modifier.fillMaxWidth(),
        solidShape = RoundedCornerShape(18.dp),
        glassShape = RoundedCornerShape(26.dp),
        solidContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        glassIntensity = AetherGlassIntensity.PROMINENT,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SavedSourceRow(
    source: MediaSourceConfig,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val icon = when (source.type) {
        MediaSourceType.SMB -> Icons.Rounded.Dns
        MediaSourceType.WEBDAV -> Icons.Rounded.Cloud
        MediaSourceType.SAF_TREE -> Icons.Rounded.SdStorage
        else -> Icons.Rounded.Folder
    }
    AetherAdaptiveCard(
        modifier = Modifier.fillMaxWidth(),
        solidShape = RoundedCornerShape(16.dp),
        glassShape = RoundedCornerShape(22.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(source.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    QualityBadge(text = source.type.name)
                }
                val safeDisplayUri = source.rootUri.replace(Regex("://[^@]+@"), "://***@")
                Text(
                    text = safeDisplayUri,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "移除来源")
            }
        }
    }
}

@Composable
private fun BrowseEntryRow(
    entry: BrowseEntry,
    onClick: () -> Unit,
) {
    val icon = when {
        entry.isDirectory -> Icons.Rounded.Folder
        entry.mediaType == MediaType.AUDIO -> Icons.Rounded.AudioFile
        entry.mediaType == MediaType.VIDEO -> Icons.Rounded.VideoFile
        else -> Icons.Rounded.InsertDriveFile
    }
    val tint = when {
        entry.isDirectory -> MaterialTheme.colorScheme.primary
        entry.mediaType != null -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val isGlass = isLiquidGlassStyle
    val rowInteraction = remember { MutableInteractionSource() }
    val (launchModifier, captureLaunchOrigin) = rememberWindowLaunchAnchor(cornerRadius = 20.dp)
    val triggerClick: () -> Unit = {
        if (!entry.isDirectory && entry.mediaType != null) {
            captureLaunchOrigin()
        }
        onClick()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(launchModifier)
            .aetherPressScale(rowInteraction, pressedScale = 0.98f)
            .then(
                if (isGlass) {
                    Modifier.liquidGlassSurface(
                        shape = RoundedCornerShape(20.dp),
                        intensity = AetherGlassIntensity.SUBTLE,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = rowInteraction,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = entry.isDirectory || entry.mediaType != null,
                onClick = triggerClick,
            )
            .padding(horizontal = if (isGlass) 14.dp else 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!entry.isDirectory && entry.sizeBytes > 0L) {
                Text(
                    text = MediaFormatters.formatFileSize(entry.sizeBytes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        entry.mediaType?.let { type ->
            AssistChip(
                onClick = triggerClick,
                label = { Text(if (type == MediaType.AUDIO) "播放音频" else "播放视频") },
            )
        }
    }
}

@Composable
private fun AddSmbSourceDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, host: String, share: String, username: String, password: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var share by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加 SMB 局域网共享 (NAS)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("备注名称") }, singleLine = true)
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("服务器 IP / 主机名") }, placeholder = { Text("192.168.1.100") }, singleLine = true)
                OutlinedTextField(value = share, onValueChange = { share = it }, label = { Text("共享目录名 (Share)") }, placeholder = { Text("Media") }, singleLine = true)
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名（匿名可留空）") }, singleLine = true)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name, host, share, username, password) },
                enabled = host.isNotBlank() && share.isNotBlank(),
            ) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun AddWebDavSourceDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String, username: String, password: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加 WebDAV 网盘 / NAS") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("备注名称") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("WebDAV 地址") }, placeholder = { Text("https://nas.local/dav/") }, singleLine = true)
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, singleLine = true)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(name, url, username, password) },
                enabled = url.isNotBlank(),
            ) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun DirectStreamUrlDialog(
    onDismiss: () -> Unit,
    onPlay: (String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("打开网络流媒体 (HLS / DASH / HTTP)") },
        text = {
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("媒体流 URL") },
                placeholder = { Text("https://example.com/stream.m3u8") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onPlay(url) }, enabled = url.isNotBlank()) { Text("立即播放") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
