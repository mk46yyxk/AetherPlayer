package com.aether.player.feature.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.player.core.common.text.TextCharsetDecoder
import com.aether.player.core.designsystem.component.AetherAdaptiveCard
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.aetherFilterChipBorder
import com.aether.player.core.designsystem.component.aetherFilterChipColors
import com.aether.player.core.designsystem.component.liquidGlassSurface
import com.aether.player.core.designsystem.component.rememberWindowLaunchAnchor
import com.aether.player.core.designsystem.theme.AetherHdrCyan
import com.aether.player.core.designsystem.theme.LocalFloatingChromeInsets
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import com.aether.player.core.model.DecoderMode
import com.aether.player.core.model.ThemeMode
import com.aether.player.core.model.UiDesignStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onOpenDspControl: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences = state.preferences
    val isGlass = isLiquidGlassStyle
    val chromeInsets = LocalFloatingChromeInsets.current

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val json = viewModel.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                viewModel.notifyExportSuccess()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
            viewModel.importBackupJson(TextCharsetDecoder.decode(bytes))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = if (isGlass) 16.dp else 20.dp,
            end = if (isGlass) 16.dp else 20.dp,
            top = 10.dp + chromeInsets.calculateTopPadding(),
            bottom = chromeInsets.calculateBottomPadding() + 20.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(if (isGlass) 14.dp else 16.dp),
    ) {
        state.statusMessage?.let { msg ->
            item {
                AetherAdaptiveCard(
                    solidShape = RoundedCornerShape(14.dp),
                    glassShape = RoundedCornerShape(22.dp),
                    solidContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    glassIntensity = AetherGlassIntensity.PROMINENT,
                    glassTintColor = MaterialTheme.colorScheme.secondary,
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isGlass) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        // 1. UI Design Style & Layout Switcher + Theme Mode
        item {
            SettingsSectionContainer(title = "界面设计风格与布局") {
                Text(
                    text = "可在「纯色极简」与「液态玻璃」间实时切换，同时自动适配对应的导航、卡片、播放页与 HUD 空间布局。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DesignStylePreviewCard(
                        style = UiDesignStyle.SOLID,
                        title = "纯色极简",
                        subtitle = "停靠底栏 · 纯色清晰卡片",
                        selected = preferences.uiDesignStyle == UiDesignStyle.SOLID,
                        onClick = { viewModel.setUiDesignStyle(UiDesignStyle.SOLID) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    DesignStylePreviewCard(
                        style = UiDesignStyle.LIQUID_GLASS,
                        title = "液态玻璃",
                        subtitle = "光学折射 · 顶部渐进模糊",
                        selected = preferences.uiDesignStyle == UiDesignStyle.LIQUID_GLASS,
                        onClick = { viewModel.setUiDesignStyle(UiDesignStyle.LIQUID_GLASS) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text("色彩模式", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> "跟随系统"
                            ThemeMode.LIGHT -> "浅色"
                            ThemeMode.DARK -> "深色"
                            ThemeMode.AMOLED -> "纯黑 OLED"
                        }
                        val selected = preferences.themeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setThemeMode(mode) },
                            label = { Text(label) },
                            colors = aetherFilterChipColors(),
                            border = aetherFilterChipBorder(selected),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "动态取色 (Material You)",
                    subtitle = "Android 12+ 自动提取壁纸主题色并同步至液态玻璃光晕",
                    checked = preferences.useDynamicColor,
                    onCheckedChange = viewModel::setUseDynamicColor,
                )
            }
        }

        // 2. Lossless Audio Output & DSP
        item {
            SettingsSectionContainer(title = "无损音频输出与 DSP") {
                SettingsSwitchRow(
                    title = "Pure Direct 发烧直通模式",
                    subtitle = "旁路全部软件 DSP 与均衡器，保障原始无损输出",
                    checked = preferences.pureDirectAudio,
                    onCheckedChange = viewModel::setPureDirectAudio,
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "USB DAC 位精确直通 (Android 14+)",
                    subtitle = "外接 USB DAC 时自动协商 BIT_PERFECT 动态采样率",
                    checked = preferences.preferBitPerfectUsb,
                    onCheckedChange = viewModel::setPreferBitPerfectUsb,
                )
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "32-bit Float 高解析度输出",
                    subtitle = "避免 24-bit/32-bit 无损音频被截断至 16-bit PCM",
                    checked = preferences.enableFloatAudioOutput,
                    onCheckedChange = viewModel::setEnableFloatAudioOutput,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val (dspLaunchModifier, captureDspOrigin) = rememberWindowLaunchAnchor(cornerRadius = 20.dp)
                OutlinedButton(
                    onClick = {
                        captureDspOrigin()
                        onOpenDspControl()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(dspLaunchModifier),
                ) {
                    Text("打开 10 段均衡器、ReplayGain 与音频信号链路控制台")
                }
            }
        }

        // 3. Video Decoder & Gestures
        item {
            SettingsSectionContainer(title = "视频解码引擎与手势") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DecoderMode.entries.forEach { mode ->
                        val label = when (mode) {
                            DecoderMode.AUTO -> "自动 (Media3 + MPV 兜底)"
                            DecoderMode.HARDWARE -> "强制硬解 (HW)"
                            DecoderMode.SOFTWARE -> "FFmpeg 软解 (SW)"
                            DecoderMode.MPV -> "全局 libmpv 专业引擎"
                        }
                        val selected = preferences.decoderMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setDecoderMode(mode) },
                            label = { Text(label) },
                            colors = aetherFilterChipColors(),
                            border = aetherFilterChipBorder(selected),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("双击快进 / 快退时长", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        val selected = preferences.doubleTapSeekSeconds == sec
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setDoubleTapSeekSeconds(sec) },
                            label = { Text("${sec} 秒") },
                            colors = aetherFilterChipColors(),
                            border = aetherFilterChipBorder(selected),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SettingsSwitchRow(
                    title = "记忆视频播放进度（断点续播）",
                    subtitle = "下次打开视频自动恢复上次毫秒级位置",
                    checked = preferences.rememberVideoPosition,
                    onCheckedChange = viewModel::setRememberVideoPosition,
                )
            }
        }

        // 4. Library Management
        item {
            SettingsSectionContainer(title = "媒体库扫描过滤") {
                Text("忽略短音频时长阈值", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 15, 30, 60).forEach { sec ->
                        val selected = preferences.minAudioDurationSec == sec
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setMinAudioDurationSec(sec) },
                            label = { Text(if (sec == 0) "不过滤" else "< ${sec}s") },
                            colors = aetherFilterChipColors(),
                            border = aetherFilterChipBorder(selected),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = viewModel::triggerFullRescan,
                    enabled = !state.isScanning,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (state.isScanning) "正在扫描中..." else "立即增量扫描本地媒体库")
                }
            }
        }

        // 5. JSON Backup & Restore
        item {
            SettingsSectionContainer(title = "数据备份与恢复 (JSON)") {
                Text(
                    text = "支持将界面设计风格、主题、无损音频设置、自定义 10 段均衡器预设及歌单导出为本地 JSON 文件随时迁移恢复。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { exportBackupLauncher.launch("aether_backup.json") },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导出备份")
                    }
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导入恢复")
                    }
                }
            }
        }

        // 6. Live Pluggable Architecture Diagnostics
        item {
            val appVersionName = remember(context) {
                runCatching {
                    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        context.packageManager.getPackageInfo(
                            context.packageName,
                            PackageManager.PackageInfoFlags.of(0),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageInfo(context.packageName, 0)
                    }
                    info.versionName
                }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.2.6"
            }
            val aboutContent: @Composable ColumnScope.() -> Unit = {
                Text("版本：AetherPlayer v$appVersionName", style = MaterialTheme.typography.titleSmall)
                Text("播放引擎 (${state.plugins.engines.size})：${state.plugins.engines.joinToString(" / ")}", style = MaterialTheme.typography.bodyMedium)
                Text("数据源插件 (${state.plugins.dataSources.size})：${state.plugins.dataSources.joinToString(" / ")}", style = MaterialTheme.typography.bodyMedium)
                Text("DSP 插件 (${state.plugins.dspEffects.size})：${state.plugins.dspEffects.joinToString(" / ")}", style = MaterialTheme.typography.bodyMedium)
                Text("歌词源 (${state.plugins.lyricsProviders.size})：${state.plugins.lyricsProviders.joinToString(" → ")}", style = MaterialTheme.typography.bodyMedium)
                Text("字幕源 (${state.plugins.subtitleProviders.size})：${state.plugins.subtitleProviders.joinToString(" → ")}", style = MaterialTheme.typography.bodyMedium)
            }
            SettingsSectionContainer(
                title = "已挂载插件与关于 AetherPlayer",
                showBottomDivider = false,
            ) {
                if (isGlass) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        content = aboutContent,
                    )
                } else {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            content = aboutContent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionContainer(
    title: String,
    showBottomDivider: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (isLiquidGlassStyle) {
        AetherAdaptiveCard(
            modifier = Modifier.fillMaxWidth(),
            glassShape = RoundedCornerShape(26.dp),
            glassIntensity = AetherGlassIntensity.REGULAR,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                SettingsSectionTitle(title)
                Spacer(modifier = Modifier.height(10.dp))
                content()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsSectionTitle(title)
            Spacer(modifier = Modifier.height(8.dp))
            content()
            if (showBottomDivider) {
                HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun DesignStylePreviewCard(
    style: UiDesignStyle,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isGlassActive = isLiquidGlassStyle
    val highlightColor = MaterialTheme.colorScheme.primary
    val cardShape = RoundedCornerShape(22.dp)

    val containerModifier = if (isGlassActive) {
        modifier
            .liquidGlassSurface(
                shape = cardShape,
                intensity = if (selected) AetherGlassIntensity.PROMINENT else AetherGlassIntensity.SUBTLE,
                tintColor = if (selected) highlightColor else null,
            )
            .then(
                if (selected) {
                    Modifier.border(BorderStroke(2.dp, highlightColor), cardShape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
    } else {
        modifier
            .clip(cardShape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) highlightColor else MaterialTheme.colorScheme.outlineVariant,
                shape = cardShape,
            )
            .clickable(onClick = onClick)
    }

    Column(
        modifier = containerModifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Miniature live visual schematic of the corresponding UI layout
        if (style == UiDesignStyle.LIQUID_GLASS) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                highlightColor.copy(alpha = 0.72f),
                                AetherHdrCyan.copy(alpha = 0.56f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f),
                            ),
                        ),
                    )
                    .padding(7.dp),
            ) {
                // Floating top glass pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.36f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(50)),
                )
                // Floating frosted glass cards
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.28f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
                        )
                    }
                }
                // Detached floating glass capsule dock
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.86f)
                        .height(16.dp)
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.42f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(50)),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(2.dp)
                            .width(26.dp)
                            .height(12.dp)
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.78f)),
                    )
                }
            }
        } else {
            // Solid Material 3 docked schematic
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Docked solid top bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
                // Flat list rows
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    )
                }
                // Docked full-width bottom nav bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 18.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(highlightColor),
                    )
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = if (style == UiDesignStyle.LIQUID_GLASS) Icons.Rounded.AutoAwesome else Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = if (selected) highlightColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) highlightColor else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "已选中",
                    tint = highlightColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
