package dev.veil.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import dev.veil.launcher.data.NextDnsStats
import dev.veil.launcher.data.WatchItem
import dev.veil.launcher.AppSheet
import dev.veil.launcher.LauncherState
import dev.veil.launcher.Screen

@Composable
fun VeilApp(state: LauncherState) {
    // A launcher must never "exit" on Back; sub-screens go back to Home.
    BackHandler(enabled = true) {
        when (state.screen) {
            Screen.HOME -> Unit
            Screen.DRAWER -> { Sfx.back(); state.screen = Screen.HOME }
            Screen.CONNECT -> { Sfx.back(); state.connectBack() }
        }
    }
    // Once Ambient fully covers the screen, stop drawing the page underneath it.
    val covered by androidx.compose.runtime.produceState(false, state.ambient) {
        value = false
        if (state.ambient) { kotlinx.coroutines.delay(1_000); value = true }
    }
    Box(Modifier.fillMaxSize().background(Veil.Bg).graphicsLayer { alpha = if (covered) 0f else 1f }) {
        AnimatedContent(
            targetState = state.screen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "screen",
        ) { screen ->
            when (screen) {
                Screen.HOME -> HomeScreen(state)
                Screen.DRAWER -> DrawerScreen(state)
                Screen.CONNECT -> ConnectScreen(state)
            }
        }
    }
    state.sheet?.let { AppMenu(state, it) }
    if (state.privacySheet) PrivacyMenu(state)
    if (state.allowSheet) AllowMenu(state)
    if (state.musicSheet) MusicMenu(state)
    state.watchSheet?.let { WatchMenu(state, it) }

    // Short confirmation ("Marked … as watched"), bottom centre
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = state.toast != null,
            enter = fadeIn(tween(200)) + slideInVertically(tween(250)) { it / 2 },
            exit = fadeOut(tween(300)),
        ) {
            Text(
                state.toast ?: "", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Veil.Ink,
                modifier = Modifier.padding(bottom = 30.dp).clip(RoundedCornerShape(50)).background(Veil.Text)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
    if (state.weatherPicker) WeatherPicker(state)
    if (state.vizSettingsOpen) VizSettingsDialog(state)
    if (state.updateDialog) UpdateDialog(state)

    // Veil Ambient sits above everything; any button press (handled in MainActivity) dismisses it.
    AnimatedVisibility(visible = state.ambient, enter = fadeIn(tween(900)), exit = fadeOut(tween(350))) {
        AmbientScreen(
            track = state.nowPlaying.track,
            items = state.items,
            weather = state.weather,
            blocked = state.blockedToday,
            dnsOn = state.dnsOn,
            visualizer = state.musicStyle == "viz" && state.visualizerAllowed,
            weeklyBlocked = state.dnsWeekly?.blocked,
            seasonal = state.seasonal,
            lyrics = state.lyricsMusic,
        )
    }

    // Wake-up intro, above everything
    if (state.intro != LauncherState.Intro.NONE) {
        IntroOverlay(running = state.intro == LauncherState.Intro.PLAYING) {
            state.intro = LauncherState.Intro.NONE
        }
    }
}

@Composable
private fun PrivacyMenu(state: LauncherState) {
    val actions = buildList {
        when {
            state.dnsOn -> {
                add(SheetAction("Pausar 15 minutos", VeilIcons.Timer) { state.pauseDns(15) })
                add(SheetAction("Pausar 1 hora", VeilIcons.Timer) { state.pauseDns(60) })
                add(SheetAction("Apagar", VeilIcons.ShieldOff) { state.turnDnsOff() })
            }
            state.dnsPaused -> {
                add(SheetAction("Reanudar ya", VeilIcons.ShieldOn) { state.turnDnsOn() })
                add(SheetAction("Pausar 1 hora desde ahora", VeilIcons.Timer) { state.pauseDns(60) })
                add(SheetAction("Apagar", VeilIcons.ShieldOff) { state.turnDnsOff() })
            }
            else -> add(SheetAction("Encender", VeilIcons.ShieldOn) { state.turnDnsOn() })
        }
        add(SheetAction("Proveedor: ${state.dnsProvider}", VeilIcons.Info) { state.cycleDnsProvider() })
        if (NextDnsStats.enabled) add(SheetAction("Excepciones", VeilIcons.Check) { state.openAllowSheet() })
    }
    ActionSheet(title = "Bloqueo de anuncios · ${state.dnsProvider}", actions = actions, onDismiss = { state.privacySheet = false })
}

/** NextDNS exceptions: recently blocked domains to let through, and exceptions you can take back. */
@Composable
private fun AllowMenu(state: LauncherState) {
    val actions = buildList {
        if (state.allowLoading) add(SheetAction("Cargando…", VeilIcons.Timer) { state.openAllowSheet() })
        state.allowRecent.forEach { d -> add(SheetAction("Permitir $d", VeilIcons.Check) { state.allowDomain(d) }) }
        state.allowCurrent.forEach { d -> add(SheetAction("Quitar excepción: $d", VeilIcons.Unpin) { state.removeAllowed(d) }) }
        if (!state.allowLoading && isEmpty()) add(SheetAction("Nada bloqueado hace poco", VeilIcons.Info) { })
    }
    ActionSheet(title = "Excepciones del bloqueo", actions = actions, onDismiss = { state.allowSheet = false })
}

@Composable
private fun WatchMenu(state: LauncherState, item: WatchItem) {
    val actions = listOf(
        SheetAction("Reproducir", VeilIcons.Play) { state.open(item) },
        SheetAction("Marcar como visto", VeilIcons.Check) { state.markWatched(item) },
        SheetAction("Quitar de Continuar viendo", VeilIcons.Unpin) { state.removeFromRow(item) },
    )
    val title = if (item.isMovie) item.title else "${item.title} · T${item.season} E${item.episode}"
    ActionSheet(title = title, actions = actions, onDismiss = { state.watchSheet = null })
}

@Composable
private fun MusicMenu(state: LauncherState) {
    val track = state.nowPlaying.track
    val appName = track?.let { t -> state.apps.firstOrNull { it.pkg == t.pkg }?.label } ?: "app"
    val actions = listOf(
        SheetAction("Abrir $appName", VeilIcons.Play) { state.openNowPlayingApp() },
        SheetAction("Chronos Ambient", VeilIcons.Sparkle) { state.startAmbient() },
    )
    ActionSheet(title = track?.title ?: "Reproduciendo ahora", actions = actions, onDismiss = { state.musicSheet = false })
}

@Composable
private fun AppMenu(state: LauncherState, sheet: AppSheet) {
    val app = sheet.app
    val actions = buildList {
        if (sheet.fromHome) {
            val pinned = state.pinnedApps
            val i = pinned.indexOfFirst { it.pkg == app.pkg }
            add(SheetAction("Abrir", VeilIcons.Play) { state.launch(app) })
            if (i > 0) add(SheetAction("Mover a la izquierda", VeilIcons.Left) { state.move(app, -1) })
            if (i in 0 until pinned.lastIndex) add(SheetAction("Mover a la derecha", VeilIcons.Right) { state.move(app, +1) })
            add(SheetAction("Quitar de Inicio", VeilIcons.Unpin) { state.unpin(app) })
        } else {
            if (state.isPinned(app)) add(SheetAction("Quitar de Inicio", VeilIcons.Unpin) { state.unpin(app) })
            else add(SheetAction("Fijar en Inicio", VeilIcons.Pin) { state.pin(app) })
            add(SheetAction("Abrir", VeilIcons.Play) { state.launch(app) })
            add(SheetAction("Info de la app", VeilIcons.Info) { state.openAppInfo(app) })
        }
    }
    ActionSheet(title = app.label, actions = actions, onDismiss = { state.sheet = null })
}
