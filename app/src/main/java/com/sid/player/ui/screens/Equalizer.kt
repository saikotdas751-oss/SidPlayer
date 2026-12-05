package com.sid.player.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sid.player.data.AppSettings
import com.sid.player.playback.EqInfo
import com.sid.player.ui.components.*
import com.sid.player.ui.theme.*

@Composable
fun EqualizerScreen(
    info: EqInfo,
    settings: AppSettings,
    onBack: () -> Unit,
    onEnable: (Boolean) -> Unit,
    onPreset: (Int) -> Unit,
    onBand: (Int, Int) -> Unit,
    onBandsCommit: () -> Unit,
    onBassEnable: (Boolean) -> Unit,
    onBassStrength: (Int) -> Unit,
    onBassCommit: (Int) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(SidColors.Background).statusBarsPadding().navigationBarsPadding()
    ) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SidIconButton(Icons.Rounded.ArrowBack, "Back", onBack)
            Text("EQUALIZER", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 3.sp), color = SidColors.TextPrimary, modifier = Modifier.weight(1f))
            if (info.available) SidSwitch(settings.eqEnabled, onEnable, Modifier.padding(end = 12.dp))
        }

        if (!info.available) {
            Unavailable(info.reason ?: "Equalizer is not available on this device.")
            return@Column
        }

        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            val on = settings.eqEnabled

            Spacer(Modifier.height(8.dp))
            Text("PRESETS", style = MaterialTheme.typography.labelSmall, color = SidColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            if (info.presets.isEmpty()) {
                Text("This device offers no built-in presets. Use the bands below.", style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(info.presets) { i, name ->
                        val selected = settings.eqPreset == i
                        val bg by animateColorAsState(if (selected) SidColors.Red else SidColors.Card, tween(Motion.Medium), label = "presetBg")
                        Box(
                            Modifier
                                .redGlow(enabled = selected && on, corner = 20.dp, radius = 8.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(bg)
                                .sidClickable(enabled = on, onClick = { onPreset(i) })
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text(name, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else SidColors.TextSecondary)
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("BANDS", style = MaterialTheme.typography.labelSmall, color = SidColors.TextSecondary)
            Spacer(Modifier.height(12.dp))

            val range = (info.maxLevelMb - info.minLevelMb).coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(260.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (b in 0 until info.bandCount) {
                    val level = info.levelsMb.getOrElse(b) { 0 }
                    BandSlider(
                        fraction = (level - info.minLevelMb).toFloat() / range,
                        label = freqLabel(info.centerFreqHz.getOrElse(b) { 0 }),
                        dbLabel = "%+.0f dB".format(level / 100f),
                        enabled = on,
                        onFraction = { f -> onBand(b, (info.minLevelMb + f * range).toInt().coerceIn(info.minLevelMb, info.maxLevelMb)) },
                        onCommit = onBandsCommit,
                    )
                }
            }
            if (!on) Text("Turn the equalizer on to use presets and bands.", style = MaterialTheme.typography.bodySmall, color = SidColors.TextSecondary)

            Spacer(Modifier.height(28.dp))
            SidCard(Modifier.fillMaxWidth(), selected = settings.bassEnabled && info.bassBoostAvailable, corner = 20.dp) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Bass boost", style = MaterialTheme.typography.titleMedium, color = SidColors.TextPrimary)
                            Text(
                                when {
                                    !info.bassBoostAvailable -> "Not supported on this device"
                                    !info.bassBoostStrengthSupported -> "On/off only on this device"
                                    else -> "Adjustable strength"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (info.bassBoostAvailable) SidColors.TextSecondary else Color(0xFFFF6B6B),
                            )
                        }
                        SidSwitch(settings.bassEnabled, onBassEnable, enabled = info.bassBoostAvailable)
                    }
                    AnimatedVisibility(settings.bassEnabled && info.bassBoostAvailable && info.bassBoostStrengthSupported) {
                        var local by remember(settings.bassStrength) { mutableFloatStateOf(settings.bassStrength.toFloat()) }
                        Column {
                            Spacer(Modifier.height(10.dp))
                            Slider(
                                value = local,
                                onValueChange = { local = it; onBassStrength(it.toInt()) },
                                onValueChangeFinished = { onBassCommit(local.toInt()) },
                                valueRange = 0f..1000f,
                                colors = SliderDefaults.colors(thumbColor = SidColors.Red, activeTrackColor = SidColors.Red, inactiveTrackColor = SidColors.Divider),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}


private fun freqLabel(hz: Int) = if (hz >= 1000) "${hz / 1000}k" else "$hz"

@Composable
private fun Unavailable(reason: String) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.Warning, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(16.dp))
        Text("Equalizer unavailable", style = MaterialTheme.typography.titleMedium, color = SidColors.TextPrimary)
        Spacer(Modifier.height(8.dp))
        Text(reason, style = MaterialTheme.typography.bodyMedium, color = SidColors.TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Vertical neon band: drag the fill to set the level. Glows while it carries gain. */
@Composable
private fun BandSlider(fraction: Float, label: String, dbLabel: String, enabled: Boolean, onFraction: (Float) -> Unit, onCommit: () -> Unit) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(Motion.Fast), label = "band")
    Column(Modifier.width(54.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(dbLabel, style = MaterialTheme.typography.labelSmall, color = if (enabled) SidColors.TextPrimary else SidColors.TextSecondary)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .weight(1f)
                .width(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(SidColors.Card)
                .pointerInput(enabled) {
                    if (enabled) detectVerticalDragGestures(
                        onDragStart = { onFraction(1f - (it.y / size.height).coerceIn(0f, 1f)) },
                        onVerticalDrag = { c, _ -> onFraction(1f - (c.position.y / size.height).coerceIn(0f, 1f)) },
                        onDragEnd = onCommit,
                        onDragCancel = onCommit,
                    )
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animated.coerceAtLeast(0.04f))
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (enabled) SidColors.Red else SidColors.Divider)
                    .redGlow(enabled = enabled && animated > 0.5f, corner = 17.dp, radius = 8.dp, alpha = 0.5f)
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = SidColors.TextSecondary)
    }
}
