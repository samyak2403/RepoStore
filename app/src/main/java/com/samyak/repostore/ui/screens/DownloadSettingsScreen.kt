package com.samyak.repostore.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samyak.repostore.R
import com.samyak.repostore.RepoStoreApp
import com.samyak.repostore.data.prefs.DownloadSettings
import com.samyak.repostore.data.prefs.DownloadSettingsStore
import com.samyak.repostore.ui.cards.applePressableCard
import com.samyak.repostore.ui.cards.rememberRepoStoreCardColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val PRESET_GHPROXY = "https://gh-proxy.com/"
private const val PRESET_GHPROXY_NET = "https://ghproxy.net/"
private const val PRESET_MIRROR_GHPROXY = "https://mirror.ghproxy.com/"

@Composable
fun DownloadSettingsRoute(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) {
        (context.applicationContext as? RepoStoreApp)?.container?.downloadSettingsStore
            ?: DownloadSettingsStore.getInstance(context)
    }

    val settings by store.settingsFlow.collectAsState(initial = DownloadSettings())
    var proxyUrlInput by remember { mutableStateOf("") }
    var hasInitializedInput by remember { mutableStateOf(false) }

    LaunchedEffect(settings.mirrorProxyUrl) {
        if (!hasInitializedInput && !settings.mirrorProxyUrl.isNullOrBlank()) {
            proxyUrlInput = settings.mirrorProxyUrl.orEmpty()
            hasInitializedInput = true
        }
    }

    DownloadSettingsScreen(
        mirrorProxyEnabled = settings.mirrorProxyEnabled,
        proxyUrl = proxyUrlInput,
        multiPartEnabled = settings.multiPartEnabled,
        threadCount = settings.threadCount,
        onBackClick = onBackClick,
        onMirrorProxyToggle = { enabled ->
            scope.launch { store.setMirrorProxyEnabled(enabled) }
        },
        onProxyUrlChange = { raw ->
            hasInitializedInput = true
            proxyUrlInput = raw
            scope.launch { store.setMirrorProxyUrl(normalizeProxyUrlInput(raw)) }
        },
        onProxyPresetClick = { presetUrl ->
            hasInitializedInput = true
            proxyUrlInput = presetUrl
            scope.launch { store.setMirrorProxyUrl(presetUrl) }
        },
        onMultiPartToggle = { enabled ->
            scope.launch { store.setMultiPartEnabled(enabled) }
        },
        onThreadCountChange = { count ->
            scope.launch { store.setThreadCount(count) }
        },
        modifier = modifier
    )
}

@Composable
fun DownloadSettingsScreen(
    mirrorProxyEnabled: Boolean,
    proxyUrl: String,
    multiPartEnabled: Boolean,
    threadCount: Int,
    onBackClick: () -> Unit,
    onMirrorProxyToggle: (Boolean) -> Unit,
    onProxyUrlChange: (String) -> Unit,
    onProxyPresetClick: (String) -> Unit,
    onMultiPartToggle: (Boolean) -> Unit,
    onThreadCountChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rememberRepoStoreCardColors()
    val tertiaryContainer = colorResource(R.color.md_theme_tertiaryContainer)
    val onTertiaryContainer = colorResource(R.color.md_theme_onTertiaryContainer)

    var sliderValue by remember(threadCount) { mutableFloatStateOf(threadCount.toFloat()) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .applePressableCard(onClick = onBackClick, scaleDown = 0.92f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                        tint = colors.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = stringResource(R.string.download_settings),
                    color = colors.onSurface,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    lineHeight = 24.sp
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                // Mirror Proxy Section
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.proxy),
                            color = colors.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.enable_mirror_proxy),
                                color = colors.onSurface,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )

                            EmeraldSwitch(
                                checked = mirrorProxyEnabled,
                                onCheckedChange = onMirrorProxyToggle,
                                contentDescription = stringResource(R.string.enable_mirror_proxy)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = proxyUrl,
                            onValueChange = onProxyUrlChange,
                            enabled = mirrorProxyEnabled,
                            singleLine = true,
                            label = { Text(stringResource(R.string.proxy_url_hint)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            trailingIcon = if (proxyUrl.isNotEmpty() && mirrorProxyEnabled) {
                                {
                                    IconButton(onClick = { onProxyUrlChange("") }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_close),
                                            contentDescription = stringResource(R.string.clear),
                                            tint = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                null
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.primary,
                                unfocusedBorderColor = colors.outline,
                                focusedLabelColor = colors.primary,
                                unfocusedLabelColor = colors.onSurfaceVariant,
                                focusedTextColor = colors.onSurface,
                                unfocusedTextColor = colors.onSurface,
                                disabledTextColor = colors.onSurfaceVariant,
                                disabledBorderColor = colors.outlineVariant,
                                disabledLabelColor = colors.onSurfaceVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = stringResource(R.string.popular_proxies),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProxyPresetChip(
                                label = stringResource(R.string.chip_ghproxy),
                                enabled = mirrorProxyEnabled,
                                onClick = { onProxyPresetClick(PRESET_GHPROXY) }
                            )
                            ProxyPresetChip(
                                label = stringResource(R.string.chip_ghproxy_net),
                                enabled = mirrorProxyEnabled,
                                onClick = { onProxyPresetClick(PRESET_GHPROXY_NET) }
                            )
                            ProxyPresetChip(
                                label = stringResource(R.string.chip_mirror_ghproxy),
                                enabled = mirrorProxyEnabled,
                                onClick = { onProxyPresetClick(PRESET_MIRROR_GHPROXY) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Multi-Part Download Section
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainerLow,
                    border = BorderStroke(0.75.dp, colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.multi_part_download),
                            color = colors.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.multi_part_description),
                            color = colors.onSurfaceVariant,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.enable_multi_part),
                                color = colors.onSurface,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )

                            EmeraldSwitch(
                                checked = multiPartEnabled,
                                onCheckedChange = onMultiPartToggle,
                                contentDescription = stringResource(R.string.enable_multi_part)
                            )
                        }

                        AnimatedVisibility(visible = multiPartEnabled) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.download_threads),
                                        color = colors.onSurface,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = sliderValue.roundToInt().toString(),
                                        color = colors.primary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Slider(
                                    value = sliderValue,
                                    onValueChange = { sliderValue = it },
                                    onValueChangeFinished = {
                                        onThreadCountChange(sliderValue.roundToInt())
                                    },
                                    valueRange = DownloadSettingsStore.MIN_THREAD_COUNT.toFloat()..DownloadSettingsStore.MAX_THREAD_COUNT.toFloat(),
                                    steps = DownloadSettingsStore.MAX_THREAD_COUNT - DownloadSettingsStore.MIN_THREAD_COUNT - 1,
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.primary,
                                        activeTrackColor = colors.primary,
                                        inactiveTrackColor = colors.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    text = stringResource(R.string.thread_count_hint),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Info Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = null,
                            tint = onTertiaryContainer,
                            modifier = Modifier.size(24.dp)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = stringResource(R.string.download_settings_info),
                            color = onTertiaryContainer,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProxyPresetChip(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val colors = rememberRepoStoreCardColors()
    SuggestionChip(
        onClick = onClick,
        enabled = enabled,
        label = { Text(text = label, fontSize = 13.sp) },
        colors = SuggestionChipDefaults.suggestionChipColors(
            containerColor = colors.chipBackground,
            labelColor = colors.onSurface,
            disabledContainerColor = colors.surfaceVariant.copy(alpha = 0.5f),
            disabledLabelColor = colors.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        border = SuggestionChipDefaults.suggestionChipBorder(
            enabled = enabled,
            borderColor = colors.outlineVariant,
            disabledBorderColor = colors.outlineVariant.copy(alpha = 0.4f)
        )
    )
}

@Composable
private fun EmeraldSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val trackOnTop = colorResource(R.color.switch_track_on)
    val trackOnBottom = colorResource(R.color.switch_track_on_end)
    val trackOnBorder = colorResource(R.color.switch_track_on_border)
    val trackOffTop = colorResource(R.color.switch_track_off)
    val trackOffBottom = colorResource(R.color.switch_track_off_end)
    val trackOffBorder = colorResource(R.color.switch_track_off_border)
    val thumbTop = colorResource(R.color.switch_thumb_fill)
    val thumbBottom = colorResource(R.color.switch_thumb_fill_bottom)
    val thumbEdge = colorResource(R.color.switch_thumb_edge)
    val indicatorOn = colorResource(R.color.switch_indicator_on)
    val indicatorOff = colorResource(R.color.switch_indicator_off)

    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "emeraldSwitchProgress"
    )

    val stateLabel = if (checked) "ON" else "OFF"
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(width = 66.dp, height = 48.dp)
            .semantics {
                this.contentDescription = contentDescription
                stateDescription = stateLabel
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(width = 58.dp, height = 32.dp)) {
            val corner = size.height / 2f
            val topColor = lerp(trackOffTop, trackOnTop, progress)
            val bottomColor = lerp(trackOffBottom, trackOnBottom, progress)
            val borderColor = lerp(trackOffBorder, trackOnBorder, progress)

            drawRoundRect(
                brush = Brush.verticalGradient(listOf(topColor, bottomColor)),
                cornerRadius = CornerRadius(corner, corner),
                size = size
            )
            drawRoundRect(
                color = borderColor,
                cornerRadius = CornerRadius(corner, corner),
                size = size,
                style = Stroke(width = 1.1.dp.toPx())
            )

            // OFF ring indicator on the right side
            if (progress < 0.99f) {
                val offAlpha = 1f - progress
                drawCircle(
                    color = indicatorOff.copy(alpha = offAlpha),
                    radius = 4.2.dp.toPx(),
                    center = Offset(size.width - 14.dp.toPx(), size.height / 2f),
                    style = Stroke(width = 1.7.dp.toPx())
                )
            }

            // ON vertical bar indicator on the left side
            if (progress > 0.01f) {
                val barW = 2.5.dp.toPx()
                val barH = 10.dp.toPx()
                val barLeft = 14.dp.toPx() - barW / 2f
                val barTop = size.height / 2f - barH / 2f
                drawRoundRect(
                    color = indicatorOn.copy(alpha = progress),
                    topLeft = Offset(barLeft, barTop),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                )
            }

            val inset = 2.2.dp.toPx()
            val thumbDiameter = size.height - inset * 2f
            val thumbRadius = thumbDiameter / 2f
            val startX = inset + thumbRadius
            val endX = size.width - inset - thumbRadius
            val thumbCenterX = startX + (endX - startX) * progress
            val thumbCenterY = size.height / 2f

            // Soft drop shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.14f),
                radius = thumbRadius,
                center = Offset(thumbCenterX, thumbCenterY + 1.2.dp.toPx())
            )

            drawCircle(
                brush = Brush.verticalGradient(
                    colors = listOf(thumbTop, thumbBottom),
                    startY = thumbCenterY - thumbRadius,
                    endY = thumbCenterY + thumbRadius
                ),
                radius = thumbRadius,
                center = Offset(thumbCenterX, thumbCenterY)
            )

            drawCircle(
                color = thumbEdge,
                radius = thumbRadius,
                center = Offset(thumbCenterX, thumbCenterY),
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    }
}

internal fun normalizeProxyUrlInput(raw: String): String? {
    val url = raw.trim()
    if (url.isBlank()) return null
    val withScheme = if (!url.startsWith("http://") && !url.startsWith("https://")) {
        "https://$url"
    } else {
        url
    }
    return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
}
