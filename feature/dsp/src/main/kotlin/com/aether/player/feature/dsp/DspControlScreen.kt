package com.aether.player.feature.dsp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aether.player.core.common.format.MediaFormatters
import com.aether.player.core.designsystem.component.AetherAdaptiveCard
import com.aether.player.core.designsystem.component.AetherAlertDialog
import com.aether.player.core.designsystem.component.AetherAmbientBackdrop
import com.aether.player.core.designsystem.component.AetherGlassIconButton
import com.aether.player.core.designsystem.component.AetherGlassIntensity
import com.aether.player.core.designsystem.component.AetherSlimSlider
import com.aether.player.core.designsystem.component.LiquidGlassProgressiveTopBar
import com.aether.player.core.designsystem.component.LocalBackdropState
import com.aether.player.core.designsystem.component.LocalMenuBackdrop
import com.aether.player.core.designsystem.component.QualityBadge
import com.aether.player.core.designsystem.component.aetherBackdropSource
import com.aether.player.core.designsystem.component.aetherFilterChipBorder
import com.aether.player.core.designsystem.component.aetherFilterChipColors
import com.aether.player.core.designsystem.component.rememberAetherBackdropState
import com.aether.player.core.designsystem.theme.AetherHdrCyan
import com.aether.player.core.designsystem.theme.AetherHiResGold
import com.aether.player.core.designsystem.theme.AetherHiResGoldLight
import com.aether.player.core.designsystem.theme.LocalHazeState
import com.aether.player.core.designsystem.theme.LocalIsDarkTheme
import com.aether.player.core.designsystem.theme.isLiquidGlassStyle
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.aether.player.core.model.AudioOutputMode
import com.aether.player.core.model.AudioSignalPath
import com.aether.player.core.model.ReplayGainMode
import com.aether.player.core.playerapi.AudioOutputState
import java.util.Locale

private val ISO_BAND_LABELS = listOf(
    "31 Hz", "62 Hz", "125 Hz", "250 Hz", "500 Hz",
    "1 kHz", "2 kHz", "4 kHz", "8 kHz", "16 kHz",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DspControlScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DspViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val config = state.config
    val dspInteractive = !config.pureDirectEnabled
    var showSavePresetDialog by remember { mutableStateOf(false) }

    val isGlass = isLiquidGlassStyle

    val dspListContent: @Composable (Modifier, PaddingValues) -> Unit = { listModifier, listPadding ->
        LazyColumn(
            modifier = listModifier.fillMaxSize(),
            contentPadding = listPadding,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Live Audio Signal Path Inspector
            item {
                AudioSignalPathCard(
                    signalPath = state.signalPath,
                    outputState = state.outputState,
                )
            }

            // 2. Pure Direct Bypass Switch
            item {
                val isDark = LocalIsDarkTheme.current
                val hiResAccent = if (isDark) AetherHiResGold else AetherHiResGoldLight
                AetherAdaptiveCard(
                    solidShape = RoundedCornerShape(20.dp),
                    glassShape = RoundedCornerShape(26.dp),
                    solidContainerColor = if (config.pureDirectEnabled) {
                        hiResAccent.copy(alpha = if (isDark) 0.16f else 0.12f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    glassIntensity = if (config.pureDirectEnabled) AetherGlassIntensity.PROMINENT else AetherGlassIntensity.REGULAR,
                    glassTintColor = if (config.pureDirectEnabled) hiResAccent else null,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = if (config.pureDirectEnabled) hiResAccent else MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pure Direct 发烧直通模式", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "旁路均衡器、ReplayGain 与一切软件音效，并在外接 USB DAC (Android 14+) 时协商位精确输出。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = config.pureDirectEnabled,
                            onCheckedChange = viewModel::setPureDirect,
                        )
                    }
                }
            }

            // 3. 10-Band Graphic Equalizer Card
            item {
                AetherAdaptiveCard(
                    solidShape = RoundedCornerShape(20.dp),
                    glassShape = RoundedCornerShape(26.dp),
                    solidContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.alpha(if (dspInteractive) 1f else 0.45f),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "10 段图形均衡器",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "DynamicsProcessing 浮点引擎",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Switch(
                                checked = config.eqEnabled && dspInteractive,
                                enabled = dspInteractive,
                                onCheckedChange = viewModel::setEqEnabled,
                            )
                        }

                        // Preset selector chips
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.presets, key = { it.id }) { preset ->
                                val selected = state.activePreset?.id == preset.id
                                FilterChip(
                                    selected = selected,
                                    enabled = dspInteractive,
                                    onClick = { viewModel.selectPreset(preset) },
                                    label = { Text(preset.name) },
                                    colors = aetherFilterChipColors(),
                                    border = aetherFilterChipBorder(selected),
                                    trailingIcon = if (!preset.isBuiltIn) {
                                        {
                                            IconButton(
                                                onClick = { viewModel.deleteCustomPreset(preset.id) },
                                                modifier = Modifier.height(20.dp).width(20.dp),
                                            ) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "删除预设")
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showSavePresetDialog = true },
                                enabled = dspInteractive,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("保存当前为预设")
                            }
                            OutlinedButton(
                                onClick = viewModel::resetFlatBands,
                                enabled = dspInteractive,
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("归零")
                            }
                        }

                        // Preamp Gain
                        LabeledSliderRow(
                            label = "前置放大 (Preamp)",
                            valueText = String.format(Locale.US, "%+.1f dB", state.workingPreampDb),
                            value = state.workingPreampDb,
                            valueRange = -12f..12f,
                            enabled = dspInteractive && config.eqEnabled,
                            onValueChange = viewModel::updatePreamp,
                        )

                        HorizontalDivider()

                        // 10 ISO frequency bands
                        state.workingBandGainsDb.forEachIndexed { idx, gainDb ->
                            LabeledSliderRow(
                                label = ISO_BAND_LABELS[idx],
                                valueText = String.format(Locale.US, "%+.1f dB", gainDb),
                                value = gainDb,
                                valueRange = -12f..12f,
                                enabled = dspInteractive && config.eqEnabled,
                                onValueChange = { viewModel.updateBandGain(idx, it) },
                            )
                        }
                    }
                }
            }

            // 4. ReplayGain, Soundstage & Playback Enhancements
            item {
                AetherAdaptiveCard(
                    solidShape = RoundedCornerShape(20.dp),
                    glassShape = RoundedCornerShape(26.dp),
                    solidContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.alpha(if (dspInteractive) 1f else 0.45f),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("响度均衡与声场调校", style = MaterialTheme.typography.titleMedium)

                        Text(
                            text = "ReplayGain 响度均衡（内置软削波 Limiter）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReplayGainMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    ReplayGainMode.OFF -> "关闭"
                                    ReplayGainMode.TRACK -> "按单曲响度"
                                    ReplayGainMode.ALBUM -> "按专辑动态"
                                }
                                val selected = config.replayGainMode == mode
                                FilterChip(
                                    selected = selected,
                                    enabled = dspInteractive,
                                    onClick = { viewModel.setReplayGainMode(mode) },
                                    label = { Text(label) },
                                    colors = aetherFilterChipColors(),
                                    border = aetherFilterChipBorder(selected),
                                )
                            }
                        }

                        LabeledSliderRow(
                            label = "低音增强 (Bass Boost)",
                            valueText = "${(config.bassBoostStrength * 100).toInt()}%",
                            value = config.bassBoostStrength,
                            valueRange = 0f..1f,
                            enabled = dspInteractive,
                            onValueChange = viewModel::setBassBoost,
                        )

                        LabeledSliderRow(
                            label = "左右声道平衡",
                            valueText = when {
                                config.channelBalance < -0.02f -> "左 ${(-config.channelBalance * 100).toInt()}%"
                                config.channelBalance > 0.02f -> "右 ${(config.channelBalance * 100).toInt()}%"
                                else -> "居中"
                            },
                            value = config.channelBalance,
                            valueRange = -1f..1f,
                            enabled = dspInteractive,
                            onValueChange = viewModel::setChannelBalance,
                        )

                        LabeledSliderRow(
                            label = "切歌淡入淡出 (Crossfade)",
                            valueText = if (config.crossfadeMs <= 0) "关闭" else "${config.crossfadeMs / 1000} 秒",
                            value = (config.crossfadeMs / 1000).toFloat(),
                            valueRange = 0f..12f,
                            enabled = dspInteractive,
                            onValueChange = { viewModel.setCrossfadeSeconds(it.toInt()) },
                        )

                        ToggleRow(
                            title = "单声道合并 (Mono Downmix)",
                            subtitle = "将左右声道等比混音，单耳佩戴耳机更友好",
                            checked = config.monoDownmix,
                            enabled = dspInteractive,
                            onCheckedChange = viewModel::setMonoDownmix,
                        )

                        ToggleRow(
                            title = "自动跳过静音段落 (Skip Silence)",
                            subtitle = "播客与现场录音自动缩短空白停顿",
                            checked = config.skipSilence,
                            enabled = dspInteractive,
                            onCheckedChange = viewModel::setSkipSilence,
                        )
                    }
                }
            }
        }
    }

    val dspBackdropState = if (isGlass) rememberAetherBackdropState() else null
    if (dspBackdropState != null) {
        val dspHazeState = rememberHazeState()
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        AetherAmbientBackdrop(modifier = modifier) {
            dspListContent(
                Modifier
                    .aetherBackdropSource(dspBackdropState)
                    .hazeSource(state = dspHazeState)
                    .background(MaterialTheme.colorScheme.background),
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = statusTop + 68.dp,
                    bottom = navBottom + 24.dp,
                ),
            )
            CompositionLocalProvider(
                LocalHazeState provides dspHazeState,
                LocalBackdropState provides dspBackdropState,
            ) {
                LiquidGlassProgressiveTopBar(
                    title = "音频链路与 DSP 控制台",
                    subtitle = if (config.pureDirectEnabled) "Pure Direct 直通中" else "10 段均衡与声场调校",
                    hazeState = dspHazeState,
                    modifier = Modifier.align(Alignment.TopCenter),
                    leading = {
                        AetherGlassIconButton(
                            onClick = onBack,
                            size = 38.dp,
                            intensity = AetherGlassIntensity.SUBTLE,
                            useDynamicBackdrop = true,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            }
        }
    } else {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("音频链路与 DSP 控制台") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            },
            modifier = modifier.fillMaxSize(),
        ) { innerPadding ->
            dspListContent(
                Modifier,
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 12.dp,
                    bottom = innerPadding.calculateBottomPadding() + 20.dp,
                ),
            )
        }
    }

    CompositionLocalProvider(LocalMenuBackdrop provides dspBackdropState) {
        if (showSavePresetDialog) {
            SaveEqPresetDialog(
                onDismiss = { showSavePresetDialog = false },
                onSave = { name ->
                    viewModel.saveCurrentAsCustomPreset(name)
                    showSavePresetDialog = false
                },
            )
        }
    }
}

@Composable
private fun AudioSignalPathCard(
    signalPath: AudioSignalPath?,
    outputState: AudioOutputState,
) {
    AetherAdaptiveCard(
        solidShape = RoundedCornerShape(20.dp),
        glassShape = RoundedCornerShape(26.dp),
        solidContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        glassIntensity = AetherGlassIntensity.PROMINENT,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("实时音频信号链路", style = MaterialTheme.typography.titleMedium)
                val device = outputState.activeDevice
                if (device?.isUsbDac == true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Rounded.Usb, contentDescription = null, tint = AetherHdrCyan)
                        QualityBadge(
                            text = if (outputState.activeMode == AudioOutputMode.BIT_PERFECT_USB) {
                                "USB BIT-PERFECT"
                            } else if (device.supportsBitPerfect) {
                                "USB DAC READY"
                            } else {
                                "USB DAC"
                            },
                            containerColor = AetherHdrCyan.copy(alpha = 0.2f),
                            contentColor = AetherHdrCyan,
                        )
                    }
                }
            }

            if (signalPath == null) {
                Text(
                    text = "当前设备：${outputState.activeDevice?.name ?: "系统默认输出"}（播放任意曲目后实时显示全链路采样率与位深）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SignalStageLine(
                    step = "1. 源文件",
                    detail = listOf(
                        signalPath.sourceCodec.ifBlank { "--" },
                        MediaFormatters.formatSampleRate(signalPath.sourceSampleRateHz),
                        if (signalPath.sourceBitDepth > 0) "${signalPath.sourceBitDepth}-bit" else null,
                        if (signalPath.sourceBitrateKbps > 0) "${signalPath.sourceBitrateKbps} kbps" else null,
                        "${signalPath.sourceChannels}ch",
                    ).filterNotNull().joinToString(" · "),
                )
                SignalStageLine(
                    step = "2. 解码器",
                    detail = "${signalPath.engineName} · ${signalPath.decoderName}",
                )
                SignalStageLine(
                    step = "3. 处理层",
                    detail = if (signalPath.pureDirectActive) {
                        "Pure Direct（零软件改写直通）"
                    } else {
                        signalPath.activeDspStages.joinToString(" → ")
                    },
                )
                SignalStageLine(
                    step = "4. 输出层",
                    detail = "${signalPath.outputDeviceName} · ${signalPath.outputMode.name} (${MediaFormatters.formatSampleRate(signalPath.outputSampleRateHz)})",
                )
            }
        }
    }
}

@Composable
private fun SignalStageLine(step: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = step,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(68.dp),
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AetherSlimSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SaveEqPresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AetherAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("保存均衡器预设") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("例如：我的入耳耳机调音") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.ifBlank { "自定义预设" }) },
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
