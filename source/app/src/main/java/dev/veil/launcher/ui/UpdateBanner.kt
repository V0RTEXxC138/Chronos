package dev.veil.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import dev.veil.launcher.BuildConfig
import dev.veil.launcher.LauncherState
import dev.veil.launcher.Screen
import kotlinx.coroutines.delay

/** Label of the main update button, from where the download is. */
private fun updateLabel(state: LauncherState): String = when (state.updateStep) {
    LauncherState.UpdateStep.DOWNLOADING -> "Descargando… ${state.updateProgress}%"
    LauncherState.UpdateStep.READY -> "Instalar"
    else -> if (state.updateError != null) "Reintentar" else "Actualizar ahora"
}

/** The main update button: downloads the new APK, then opens the installer. Shared by the card and the details window. */
@Composable
fun UpdateActionPill(state: LauncherState, modifier: Modifier = Modifier) {
    Pill(
        onClick = { state.installUpdate() },
        padding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
        modifier = modifier,
    ) { Text(updateLabel(state), fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

/**
 * The "new version" notification: a small card at the top right of Home when Chronos opens. OK on "Actualizar ahora"
 * downloads and installs it (progress shown right here); "Luego" dismisses it. It never covers a menu or Ambient.
 */
@Composable
fun UpdateBanner(state: LauncherState) {
    val u = state.availableUpdate
    val busy = state.sheet != null || state.privacySheet || state.allowSheet || state.musicSheet || state.watchSheet != null ||
        state.weatherPicker || state.vizSettingsOpen || state.updateDialog || state.veilMenuOpen || state.ambient ||
        state.screen != Screen.HOME || state.intro != LauncherState.Intro.NONE
    val visible = state.updateBanner && u != null && !busy
    val primary = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().padding(top = 22.dp, end = 26.dp), contentAlignment = Alignment.TopEnd) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(250)) + slideInVertically(tween(350)) { -it / 2 },
            exit = fadeOut(tween(250)),
        ) {
            Column(
                Modifier.width(300.dp).clip(RoundedCornerShape(16.dp)).background(Veil.Sheet)
                    .border(1.dp, Veil.Line, RoundedCornerShape(16.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(VeilIcons.Sparkle, contentDescription = null, modifier = Modifier.size(14.dp), tint = Veil.Accent)
                    Text("ACTUALIZACIÓN DISPONIBLE", fontSize = 8.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, color = Veil.Accent)
                }
                Text(
                    "Chronos ${u?.sha?.removePrefix("v").orEmpty()} disponible",
                    fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    "Tienes la versión ${BuildConfig.VERSION_NAME}. Se instala encima y conserva tus ajustes.",
                    fontSize = 9.5.sp, lineHeight = 13.sp, color = Veil.Text.copy(alpha = 0.65f),
                )
                if (state.updateStep == LauncherState.UpdateStep.DOWNLOADING) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Veil.Text.copy(alpha = 0.15f))) {
                        Box(
                            Modifier.fillMaxWidth(state.updateProgress / 100f).height(4.dp)
                                .clip(RoundedCornerShape(50)).background(Veil.Accent),
                        )
                    }
                }
                state.updateError?.let {
                    Text(it, fontSize = 9.sp, lineHeight = 12.sp, color = Veil.Text.copy(alpha = 0.85f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UpdateActionPill(state, Modifier.focusRequester(primary))
                    Pill(
                        onClick = { state.dismissUpdateBanner() },
                        padding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
                    ) { Text("Luego", fontSize = 10.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
    // Focus goes to the button a moment after it appears, so OK installs straight away.
    LaunchedEffect(visible) {
        if (visible) { delay(700); runCatching { primary.requestFocus() } }
    }
}
