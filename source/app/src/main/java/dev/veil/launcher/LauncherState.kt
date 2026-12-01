package dev.veil.launcher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import dev.veil.launcher.data.AppEntry
import dev.veil.launcher.data.Apps
import dev.veil.launcher.data.BadClientId
import dev.veil.launcher.data.ContinueWatching
import dev.veil.launcher.data.DeviceCode
import dev.veil.launcher.data.MdbList
import dev.veil.launcher.data.WeTrakr
import dev.veil.launcher.data.Poll
import dev.veil.launcher.data.Service
import dev.veil.launcher.data.Simkl
import dev.veil.launcher.data.Tracker
import dev.veil.launcher.data.NetflixHistory
import dev.veil.launcher.data.NetflixWatchNext
import dev.veil.launcher.data.NextDnsStats
import dev.veil.launcher.data.NowPlaying
import dev.veil.launcher.data.PrivateDns
import dev.veil.launcher.data.Weather
import dev.veil.launcher.data.Tmdb
import dev.veil.launcher.data.Trakt
import dev.veil.launcher.data.VeilCache
import dev.veil.launcher.data.WatchItem
import dev.veil.launcher.ui.Lang
import dev.veil.launcher.ui.NewsItem
import dev.veil.launcher.ui.ThemeState
import dev.veil.launcher.ui.VeilThemeSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, DRAWER, CONNECT }

/** The hold-OK menu: which app it is for, and whether it was opened from the Home row. */
data class AppSheet(val app: AppEntry, val fromHome: Boolean)

/**
 * @Stable: everything the UI reads from here is Compose state (or never changes, like permissions), so
 * screens that receive this object can be skipped when nothing they show has changed.
 */
@androidx.compose.runtime.Stable
class LauncherState(private val context: Context, private val scope: CoroutineScope) {
    val trakt = Trakt(context)
    private val simkl = Simkl(context)
    private val mdblist = MdbList(context)
    private val wetrakr = WeTrakr(context)
    private val tmdb = Tmdb(BuildConfig.TMDB_KEY)
    private val prefs = context.getSharedPreferences("veil", Context.MODE_PRIVATE)

    init { Lang.en = prefs.getBoolean("lang_en", false) }

    fun toggleLanguage() {
        Lang.en = !Lang.en
        prefs.edit().putBoolean("lang_en", Lang.en).apply()
    }

    /** The one tracker Continue Watching comes from (Trakt unless you picked another). */
    var service by mutableStateOf(Service.of(prefs.getString("tracker", null)))
        private set
    val tracker: Tracker get() = trackerFor(service)
    private fun trackerFor(s: Service): Tracker = when (s) {
        Service.TRAKT -> trakt
        Service.SIMKL -> simkl
        Service.MDBLIST -> mdblist
        Service.WETRAKR -> wetrakr
    }
    /** Whether a service has a client ID in this build (otherwise it's shown as not available). */
    fun available(s: Service) = trackerFor(s).hasKeys || s == Service.TRAKT

    var screen by mutableStateOf(Screen.HOME)
    var apps by mutableStateOf<List<AppEntry>>(emptyList())
        private set
    var items by mutableStateOf<List<WatchItem>>(emptyList())
        private set

    /** "Novedades": the next/latest episode of the shows in Continue Watching, as ready-to-show text. */
    var news by mutableStateOf<List<NewsItem>>(emptyList())

    /** The TV refused to let Chronos read Netflix's Watch Next list (no READ_EPG_DATA). */
    var netflixDenied by mutableStateOf(false)

    fun openNetflix() {
        context.packageManager.getLeanbackLaunchIntentForPackage(NETFLIX_PKG)
            ?.let { start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            ?: showToast("Netflix no está instalado en esta TV")
    }
    var focused by mutableStateOf<WatchItem?>(null)
    /** Index of the last focused Continue Watching item, for the "x of N" counter. */
    var focusedIndex by mutableStateOf(0)
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var connected by mutableStateOf(tracker.isConnected)
        private set
    var deviceCode by mutableStateOf<DeviceCode?>(null)
        private set
    /** Connect screen step 1: pick Trakt, Simkl, MDBList or WeTrakr. Step 2 is the sign-in code. */
    var pickingService by mutableStateOf(true)
        private set
    var connectStatus by mutableStateOf("")
        private set
    /** Connect screen shows the "your own Trakt app" client ID field instead of a sign-in code. */
    var editingClientId by mutableStateOf(false)
        private set
    var sheet by mutableStateOf<AppSheet?>(null)

    /** Ordered package names pinned to the Home row. */
    var pins by mutableStateOf(loadPins())
        private set

    // ---- Top-bar extras: ad blocking, blocked counter, weather, now playing ----
    private val dns = PrivateDns(context)
    private val weatherSource = Weather(context)
    val nowPlaying = NowPlaying(context)

    // Remember what plays in Netflix (its Watch Next list is closed to apps like this): on every change, and every 30 s while playing.
    private fun recordNetflix(t: NowPlaying.Track) {
        if (t.pkg != NETFLIX_PKG) return
        NetflixHistory.record(context, t.title, t.artist, t.positionNow(), t.durationMs)
    }
    init {
        scope.launch { snapshotFlow { nowPlaying.track }.collect { it?.let(::recordNetflix) } }
        scope.launch {
            while (true) {
                delay(30_000)
                nowPlaying.track?.takeIf { it.playing }?.let(::recordNetflix)
            }
        }
    }
    val dnsAvailable: Boolean get() = dns.canControl
    var dnsOn by mutableStateOf(dns.isOn)
        private set
    /** The ad blocking provider in use (AdGuard, NextDNS...). The NextDNS counter and exceptions only apply to NextDNS. */
    var dnsProviderId by mutableStateOf(dns.selected.id.also { NextDnsStats.active = it == "nextdns" })
        private set
    /** When a pause ends (epoch ms), 0 when not paused. */
    var dnsResumeAt by mutableStateOf(dns.resumeAt)
        private set
    val dnsPaused: Boolean get() = dnsResumeAt > 0L && !dnsOn
    /** Updated every minute so "paused · 14 min" counts down. */
    var minuteTick by mutableStateOf(System.currentTimeMillis())
        private set
    var dnsBusy by mutableStateOf(false)
        private set
    /** Short-lived message on the privacy pill, e.g. when ad blocking had to be turned back off. */
    var dnsMessage by mutableStateOf<String?>(null)
        private set
    var blockedToday by mutableStateOf<Int?>(null)
        private set
    var weather by mutableStateOf<Weather.Now?>(null)
        private set
    /** True while the privacy pill is focused, which shows the details panel under it. */
    var privacyFocused by mutableStateOf(false)
        private set
    var dnsDetails by mutableStateOf<NextDnsStats.Details?>(null)
        private set
    val dnsProvider: String get() = dns.providers.firstOrNull { it.id == dnsProviderId }?.label ?: dns.selected.label

    /** Next provider in the list. If ad blocking was on, it is switched to the new one (and verified, like turning it on). */
    fun cycleDnsProvider() {
        if (dnsBusy) return
        val wasOn = dns.isOn
        val next = dns.cycleProvider()
        dnsProviderId = next.id
        NextDnsStats.active = next.id == "nextdns"
        lastStats = 0; lastDetails = 0
        showToast("Proveedor: ${next.label}")
        if (wasOn) changeDns(DnsAction.ON) else { dnsOn = dns.isOn; refreshExtras() }
    }

    // ---- Exceptions (NextDNS only): let a blocked domain through, or take an exception back ----

    var allowSheet by mutableStateOf(false)
    var allowLoading by mutableStateOf(false)
        private set
    var allowRecent by mutableStateOf<List<String>>(emptyList())
        private set
    var allowCurrent by mutableStateOf<List<String>>(emptyList())
        private set

    fun openAllowSheet() {
        privacySheet = false
        allowSheet = true
        loadAllow()
    }

    private fun loadAllow() {
        allowLoading = true
        scope.launch {
            val (recent, current) = withContext(Dispatchers.IO) { NextDnsStats.recentBlocked() to NextDnsStats.allowlist() }
            allowCurrent = current
            allowRecent = recent.filter { it !in current }
            allowLoading = false
        }
    }

    fun allowDomain(domain: String) = changeAllow(domain, add = true)
    fun removeAllowed(domain: String) = changeAllow(domain, add = false)

    private fun changeAllow(domain: String, add: Boolean) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { if (add) NextDnsStats.allow(domain) else NextDnsStats.removeAllowed(domain) }
            showToast(
                if (!ok) "No se pudo cambiar $domain"
                else if (add) "Permitido: $domain" else "Excepción quitada: $domain",
            )
            if (ok) { openAllowSheet() }
        }
    }
    val usesNextDns: Boolean get() = NextDnsStats.enabled
    private var lastDetails = 0L

    fun onPrivacyFocus(focused: Boolean) {
        privacyFocused = focused
        if (!focused || !NextDnsStats.enabled) return
        val now = System.currentTimeMillis()
        if (now - lastDetails < 60_000) return
        lastDetails = now
        scope.launch {
            withContext(Dispatchers.IO) { NextDnsStats.details() }?.let {
                dnsDetails = it
                blockedToday = it.blocked
            }
            withContext(Dispatchers.IO) { NextDnsStats.weekly() }?.let { setWeekly(it) }
        }
    }

    /** Last 7 days of blocking, for the privacy panel and Sunday's Ambient line. */
    var dnsWeekly by mutableStateOf<NextDnsStats.Weekly?>(null)
        private set
    private var lastWeekly = 0L
    private fun setWeekly(w: NextDnsStats.Weekly) {
        dnsWeekly = w
        VeilCache.weeklyBlocked = w.blocked
        lastWeekly = System.currentTimeMillis()
    }

    /** Snow in December, fireworks at New Year… in Veil Ambient only. */
    var seasonal by mutableStateOf(prefs.getBoolean("seasonal", true))
        private set
    fun toggleSeasonal() {
        seasonal = !seasonal
        prefs.edit().putBoolean("seasonal", seasonal).apply()
    }
    private var lastWeather = 0L
    private var lastStats = 0L

    /** Bumped every time Home is pressed, so the UI can move focus back to the start. */
    var homeTick by mutableStateOf(0)
        private set

    private var lastLoad = 0L
    private var connectJob: Job? = null

    val pinnedApps: List<AppEntry>
        get() = pins.mapNotNull { p -> apps.firstOrNull { it.pkg == p } }

    fun isPinned(app: AppEntry) = app.pkg in pins

    // ---- Pins ---------------------------------------------------------------------------------

    private fun loadPins(): List<String> {
        val saved = prefs.getString("pins", null) ?: return DEFAULT_PINS
        return saved.split('|').filter { it.isNotBlank() }
    }

    private fun savePins(list: List<String>) {
        pins = list
        prefs.edit().putString("pins", list.joinToString("|")).apply()
    }

    fun pin(app: AppEntry) { if (app.pkg !in pins) savePins(pins + app.pkg) }
    fun unpin(app: AppEntry) = savePins(pins - app.pkg)

    /** Moves a pinned app one step left (-1) or right (+1) among the apps that are installed. */
    fun move(app: AppEntry, delta: Int) {
        val visible = pinnedApps.map { it.pkg }.toMutableList()
        val i = visible.indexOf(app.pkg)
        val j = i + delta
        if (i < 0 || j !in visible.indices) return
        visible[i] = visible[j].also { visible[j] = visible[i] }
        // Keep pins for apps that are currently uninstalled at the end, so they return if reinstalled.
        savePins(visible + pins.filter { it !in visible })
    }

    // ---- Navigation ---------------------------------------------------------------------------

    fun onHomePressed() {
        if (screen == Screen.CONNECT) cancelConnect()
        sheet = null
        privacySheet = false
        allowSheet = false
        musicSheet = false
        resetIdle()
        screen = Screen.HOME
        homeTick++
    }

    fun refreshApps() {
        scope.launch {
            apps = withContext(Dispatchers.IO) { runCatching { Apps.load(context) }.getOrDefault(apps) }
        }
    }

    fun refreshWatching(force: Boolean = false) {
        connected = tracker.isConnected
        if (loading) return // Netflix's own entries are read even without a tracker connected
        val now = System.currentTimeMillis()
        if (!force && now - lastLoad < 30_000) return
        lastLoad = now
        scope.launch {
            loading = true
            try {
                val source = tracker
                val result = withContext(Dispatchers.IO) {
                    var trackerError: Exception? = null
                    val tracked: List<WatchItem> = if (!connected) emptyList() else try {
                        ContinueWatching.withArt(source.continueWatching(force), tmdb)
                    } catch (e: Exception) { trackerError = e; emptyList() }
                    // Netflix's own entries, when this TV lets Chronos read them (see NetflixWatchNext).
                    val netflix = runCatching { NetflixWatchNext.load(context) + NetflixHistory.load(context) }.getOrDefault(emptyList())
                    netflixDenied = NetflixWatchNext.denied
                    if (netflix.isEmpty()) { trackerError?.let { throw it }; tracked }
                    else (netflix + tracked).sortedByDescending { it.sortTime }.distinctBy { it.key }.take(12)
                }
                if (source !== tracker) return@launch // switched service while loading
                items = result
                VeilCache.items = result
                loadNews(result)
                val keep = result.firstOrNull { it.key == focused?.key }
                focused = keep ?: result.firstOrNull()
                focusedIndex = if (keep != null) result.indexOf(keep) else 0
                error = null
            } catch (e: Exception) {
                error = "No se pudo conectar con ${service.title}"
            } finally {
                loading = false
                connected = tracker.isConnected
            }
        }
    }

    private fun loadNews(shows: List<WatchItem>) {
        if (!tmdb.enabled) { news = emptyList(); return }
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                val today = java.time.LocalDate.now()
                shows.filter { !it.isMovie }.take(8).mapNotNull { show ->
                    runCatching {
                        val id = show.tmdb ?: tmdb.find(false, show.imdb, show.tvdb) ?: return@runCatching null
                        val ep = tmdb.episodeInfo(id) ?: return@runCatching null
                        val days = java.time.temporal.ChronoUnit.DAYS.between(today, java.time.LocalDate.parse(ep.airDay)).toInt()
                        if (!ep.upcoming && days < -14) null // nothing recent or upcoming worth showing
                        else NewsItem(show.title, ep.season, ep.episode, days, ep.upcoming, ep.airDay)
                    }.getOrNull()
                }.sortedBy { it.order }
            }
            news = found
        }
    }

    // ---- Ad blocking, counter, weather ----------------------------------------------------------

    /** One press toggles ad blocking. Turning on is verified and automatically undone if the network breaks. */
    /** OK on the pill: on â†’ off; off or paused â†’ on. */
    fun toggleDns() = changeDns(if (dns.isOn) DnsAction.OFF else DnsAction.ON)

    fun pauseDns(minutes: Int) = changeDns(DnsAction.PAUSE, minutes)
    fun turnDnsOn() = changeDns(DnsAction.ON)
    fun turnDnsOff() = changeDns(DnsAction.OFF)

    private enum class DnsAction { ON, OFF, PAUSE }

    private fun changeDns(action: DnsAction, minutes: Int = 0) {
        if (dnsBusy || !dns.canControl) return
        scope.launch {
            dnsBusy = true
            dnsMessage = null
            try {
                when (action) {
                    DnsAction.OFF -> { withContext(Dispatchers.IO) { dns.clearPause(); dns.turnOff() }; dev.veil.launcher.ui.Sfx.off() }
                    DnsAction.PAUSE -> { withContext(Dispatchers.IO) { dns.pause(minutes) }; dev.veil.launcher.ui.Sfx.off() }
                    DnsAction.ON -> {
                        withContext(Dispatchers.IO) { dns.clearPause() }
                        val ok = withContext(Dispatchers.IO) { dns.turnOnSafely() }
                        if (!ok) { dev.veil.launcher.ui.Sfx.error(); flash("Falló el bloqueo de anuncios, se apagó") }
                        else { dev.veil.launcher.ui.Sfx.on(); lastStats = 0; refreshExtras() }
                    }
                }
            } catch (e: Exception) {
                runCatching { dns.turnOff() }
                flash("Falló el bloqueo de anuncios, se apagó")
            } finally {
                dnsOn = dns.isOn
                dnsResumeAt = dns.resumeAt
                dnsBusy = false
                lastDetails = 0
                if (privacyFocused) onPrivacyFocus(true)
            }
        }
    }

    private fun flash(msg: String) {
        dnsMessage = msg
        scope.launch { delay(6_000); if (dnsMessage == msg) dnsMessage = null }
    }

    // ---- "Actualización disponible" (Veil menu row + a dot on the "veil" button; never a popup) -----------

    /** Daily check for a newer Veil on GitHub. Default from the build (UPDATE_CHECK), switchable on the TV. */
    var updateCheck by mutableStateOf(prefs.getBoolean("update_check", BuildConfig.UPDATE_CHECK))
        private set
    private var latestUpdate by mutableStateOf(
        prefs.getString("update_sha", null)?.let {
            dev.veil.launcher.data.UpdateCheck.Update(
                it, prefs.getLong("update_time", 0), prefs.getString("update_title", "").orEmpty(),
                prefs.getInt("update_code", 0), prefs.getString("update_url", "").orEmpty(),
                prefs.getString("update_apk", "").orEmpty(), prefs.getLong("update_apk_size", 0),
            )
        },
    )
    /** "Ocultar hasta la próxima actualización" belongs to the build it was chosen on; a reinstall shows it again. */
    private var hiddenUpdate by mutableStateOf(
        prefs.getString("update_hidden", null)?.takeIf { prefs.getLong("update_hidden_src", 0) == BuildConfig.SOURCE_TIME },
    )
    /** The bigger "Actualización disponible" window, opened from the Veil menu row. */
    var updateDialog by mutableStateOf(false)

    /** The newer version to mention, if any: the latest Release has a higher versionCode than this build. */
    val availableUpdate: dev.veil.launcher.data.UpdateCheck.Update?
        get() = latestUpdate?.takeIf { updateCheck && it.sha != hiddenUpdate && it.code > BuildConfig.VERSION_CODE }

    fun toggleUpdateCheck() {
        updateCheck = !updateCheck
        prefs.edit().putBoolean("update_check", updateCheck).putLong("update_checked", 0).apply()
        if (updateCheck) checkForUpdate()
    }

    /** "Ocultar hasta la próxima actualización": forgets this one; a newer commit shows again. */
    fun hideUpdate() {
        hiddenUpdate = latestUpdate?.sha
        prefs.edit().putString("update_hidden", hiddenUpdate).putLong("update_hidden_src", BuildConfig.SOURCE_TIME).apply()
    }

    // ---- In-app updater: notification on entry, download and install without leaving Chronos ----------

    enum class UpdateStep { IDLE, DOWNLOADING, READY }
    var updateStep by mutableStateOf(UpdateStep.IDLE)
        private set
    var updateProgress by mutableStateOf(0)
        private set
    var updateError by mutableStateOf<String?>(null)
        private set
    /** The notification card on Home. Shown once per launch when a newer version exists. */
    var updateBanner by mutableStateOf(false)
        private set
    private var bannerShown = false
    private var bannerJob: Job? = null
    private var updateFile: java.io.File? = null

    private fun maybeShowUpdateBanner() {
        if (bannerShown || availableUpdate == null) return
        bannerShown = true
        updateBanner = true
        bannerJob = scope.launch {
            delay(30_000)
            if (updateStep != UpdateStep.DOWNLOADING && updateError == null) dismissUpdateBanner()
        }
    }

    fun dismissUpdateBanner() {
        bannerJob?.cancel()
        if (updateBanner) { updateBanner = false; focusHome() }
    }

    /** Downloads the new APK (first press) and opens Android's installer (when it is downloaded). */
    fun installUpdate() {
        val u = availableUpdate ?: return
        if (updateStep == UpdateStep.DOWNLOADING) return
        updateError = null
        bannerJob?.cancel()
        updateFile?.takeIf { updateStep == UpdateStep.READY && it.exists() }?.let { openInstaller(it); return }
        if (u.apkUrl.isBlank()) { updateError = "Esta versión no trae un APK para descargar. Usa el código QR."; return }
        updateStep = UpdateStep.DOWNLOADING
        updateProgress = 0
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { dev.veil.launcher.data.Updater.download(context, u) { updateProgress = it } }
            }
            val file = result.getOrNull()
            if (file == null) {
                updateStep = UpdateStep.IDLE
                updateError = if (result.exceptionOrNull() is dev.veil.launcher.data.Updater.UpdateException)
                    "El archivo descargado no es una versión válida de Chronos."
                else "No se pudo descargar la actualización. Revisa la red e inténtalo de nuevo."
                return@launch
            }
            updateFile = file
            updateStep = UpdateStep.READY
            openInstaller(file)
        }
    }

    private fun openInstaller(file: java.io.File) {
        when (dev.veil.launcher.data.Updater.install(context, file)) {
            dev.veil.launcher.data.Updater.InstallResult.STARTED -> Unit
            dev.veil.launcher.data.Updater.InstallResult.NEEDS_PERMISSION ->
                updateError = "Activa «Instalar apps desconocidas» para Chronos y pulsa Instalar otra vez."
            dev.veil.launcher.data.Updater.InstallResult.FAILED ->
                updateError = "No se pudo abrir el instalador. Instala el APK con: adb install -r Chronos.apk"
        }
    }

    /** At most every two hours, silent on any failure. */
    private fun checkForUpdate() {
        if (!updateCheck) return
        val now = System.currentTimeMillis()
        maybeShowUpdateBanner() // an update found earlier is announced on entry, before the next check
        if (now - prefs.getLong("update_checked", 0) < 2 * 3600_000L) return
        prefs.edit().putLong("update_checked", now).apply()
        scope.launch {
            val u = withContext(Dispatchers.IO) { dev.veil.launcher.data.UpdateCheck.latest() } ?: return@launch
            latestUpdate = u
            prefs.edit().putString("update_sha", u.sha).putLong("update_time", u.time).putString("update_title", u.title)
                .putInt("update_code", u.code).putString("update_url", u.url)
                .putString("update_apk", u.apkUrl).putLong("update_apk_size", u.apkSize).apply()
            maybeShowUpdateBanner()
        }
    }

    /** Weather every 30 min, blocked counter every 5 min. Cheap to call often. */
    fun refreshExtras() {
        checkForUpdate()
        dnsOn = dns.isOn
        dnsResumeAt = dns.resumeAt
        val now = System.currentTimeMillis()
        minuteTick = now
        // A pause that ended while the alarm was delayed: resume now.
        if (dnsResumeAt in 1..now && !dnsOn && !dnsBusy) turnDnsOn()
        if (weatherSource.enabled && now - lastWeather > 30 * 60_000) {
            lastWeather = now
            scope.launch { withContext(Dispatchers.IO) { weatherSource.current() }?.let { weather = it; VeilCache.weather = it } }
        }
        if (NextDnsStats.enabled && now - lastWeekly > 30 * 60_000) {
            lastWeekly = now
            scope.launch { withContext(Dispatchers.IO) { NextDnsStats.weekly() }?.let { setWeekly(it) } }
        }
        if (NextDnsStats.enabled && dnsOn && now - lastStats > 5 * 60_000) {
            lastStats = now
            scope.launch {
                blockedToday = withContext(Dispatchers.IO) { NextDnsStats.blockedLast24h() } ?: blockedToday
                VeilCache.blocked = blockedToday
            }
        }
    }

    // ---- Hold-OK menus on the top-bar pills ------------------------------------------------------

    var privacySheet by mutableStateOf(false)
    var musicSheet by mutableStateOf(false)
    /** Hold menu for a Continue Watching card. */
    var watchSheet by mutableStateOf<WatchItem?>(null)

    // ---- Short confirmation message at the bottom of the screen ----
    var toast by mutableStateOf<String?>(null)
        private set
    private var toastJob: Job? = null
    fun showToast(msg: String) {
        toast = msg
        toastJob?.cancel()
        toastJob = scope.launch { delay(3_500); toast = null }
    }

    // ---- Continue Watching actions (written to the tracker, not just hidden here) ----

    private fun label(item: WatchItem) = if (item.isMovie) item.title else "${item.title} T${item.season} E${item.episode}"

    /** Adds it to your watch history on the tracker; the row then moves on to the next episode. */
    fun markWatched(item: WatchItem) = trackerAction(item, "${label(item)} marcado como visto") { tracker.markWatched(item) }

    /** Clears progress on the tracker and takes the show out of its Up Next. */
    fun removeFromRow(item: WatchItem) = trackerAction(item, "${item.title} quitado de Continuar viendo") { tracker.removeFromProgress(item) }

    private fun trackerAction(item: WatchItem, done: String, call: () -> Boolean) {
        items = items.filterNot { it.key == item.key }          // instant feedback
        if (focused?.key == item.key) focused = items.firstOrNull()
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching(call).getOrDefault(false) }
            if (ok) { dev.veil.launcher.ui.Sfx.success(); showToast(done) }
            else { dev.veil.launcher.ui.Sfx.error(); showToast("No se pudo conectar con ${service.title}. No se cambió nada") }
            lastLoad = 0
            refreshWatching(force = true)                          // pick up the next episode / restore on failure
        }
    }

    // ---- Interface sounds ----
    var sounds by mutableStateOf(dev.veil.launcher.ui.Sfx.enabled)
        private set
    fun toggleSounds() {
        sounds = !sounds
        dev.veil.launcher.ui.Sfx.setEnabled(context, sounds)
        if (sounds) dev.veil.launcher.ui.Sfx.on()
    }

    // ---- Lyrics ----
    /** Synced lyrics next to the album art in Veil music mode. */
    var lyricsMusic by mutableStateOf(context.getSharedPreferences("veil", Context.MODE_PRIVATE).getBoolean("lyrics_music", true))
        private set
    fun toggleLyricsMusic() {
        lyricsMusic = !lyricsMusic
        context.getSharedPreferences("veil", Context.MODE_PRIVATE).edit().putBoolean("lyrics_music", lyricsMusic).apply()
        if (lyricsMusic) dev.veil.launcher.ui.Sfx.on() else dev.veil.launcher.ui.Sfx.off()
    }

    // ---- Colours from artwork ----
    val artColors: Boolean get() = dev.veil.launcher.ui.ArtTint.enabled
    fun toggleArtColors() {
        val on = !artColors
        dev.veil.launcher.ui.ArtTint.setEnabled(context, on)
        if (on) dev.veil.launcher.ui.Sfx.on() else dev.veil.launcher.ui.Sfx.off()
    }

    // ---- Veil menu (drops down from the wordmark) -------------------------------------------------

    var veilMenuOpen by mutableStateOf(false)
    /** Bumped when OK opens the Veil menu, so focus moves into it. */
    var veilMenuFocusTick by mutableStateOf(0)
    var vizSettingsOpen by mutableStateOf(false)
    /** Which Veil-menu button should get focus back after its window closes ("viz", "weather"). */
    var menuReturn by mutableStateOf<String?>(null)
    /** True while the wordmark (or its menu) has focus; used to undo Android's default focus landing there. */
    var wordmarkFocused = false
    /** The last item used on Home ("app:<pkg>", "cw:<key>", "all-apps"); Home returns focus to it. */
    var lastFocusKey: String? = null
    var weatherPicker by mutableStateOf(false)
    var weatherPlace by mutableStateOf(weatherSource.placeName)
        private set
    val weatherHasOverride: Boolean get() = weatherSource.hasOverride
    val weatherDefault: String get() = weatherSource.defaultName

    fun setWeatherPlace(place: Weather.Place) {
        weatherSource.setOverride(place)
        afterWeatherChange()
    }

    fun resetWeatherPlace() {
        weatherSource.clearOverride()
        afterWeatherChange()
    }

    private fun afterWeatherChange() {
        weatherPlace = weatherSource.placeName
        weather = null
        VeilCache.weather = null
        lastWeather = 0
        refreshExtras()
    }

    fun setTheme(theme: VeilThemeSpec) = ThemeState.set(context, theme)

    /** Music mode in Veil Ambient: "veil" (album art) or "viz" (visualizer). */
    var musicStyle by mutableStateOf(prefs.getString("music_style", "veil") ?: "veil")
        private set
    val visualizerAllowed: Boolean
        get() = visualizerSupported &&
            context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** False on TVs without OpenGL ES 3.0 (the visualizer can't run there). */
    val visualizerSupported: Boolean by lazy { dev.veil.launcher.viz.VizSettings.supported(context) }

    fun chooseMusicStyle(style: String) {
        musicStyle = style
        prefs.edit().putString("music_style", style).apply()
    }

    /** Moves focus back to the first Continue Watching pill (e.g. after closing a menu). */
    fun focusHome() { homeTick++ }

    // ---- Veil Ambient (idle mode / music mode) ---------------------------------------------------

    var ambient by mutableStateOf(false)
        private set
    private var lastInput = System.currentTimeMillis()
    private var swallowKey: Int? = null

    fun startAmbient() { ambient = true }

    // ---- Wake-up intro -----------------------------------------------------------------------------

    enum class Intro { NONE, ARMED, PLAYING }
    /** ARMED = screen went off; shows a plain background so waking never flashes the old Home first. */
    var intro by mutableStateOf(Intro.NONE)
    private var screenOffAt = 0L
    private var screenOnAt = 0L

    fun playIntro() { ambient = false; intro = Intro.PLAYING }

    fun onScreenOff() {
        screenOffAt = android.os.SystemClock.elapsedRealtime()
        intro = Intro.ARMED
    }

    fun onScreenOn(veilResumed: Boolean) {
        screenOnAt = android.os.SystemClock.elapsedRealtime()
        if (intro == Intro.ARMED && veilResumed) playIntro()
    }

    /** Veil came to the front: play the intro if this is a wake-up, otherwise drop the armed state. */
    fun onResumedForIntro() {
        if (intro != Intro.ARMED) return
        val now = android.os.SystemClock.elapsedRealtime()
        when {
            screenOnAt < screenOffAt -> scope.launch {     // screen-on broadcast still on its way
                delay(1_500)
                if (intro == Intro.ARMED) playIntro()
            }
            now - screenOnAt < 15_000 -> playIntro()       // woke up and landed (or came back) Home
            else -> intro = Intro.NONE                     // TV woke into another app a while ago
        }
    }

    /** Called for every key the activity receives. Returns true if the key should be swallowed. */
    fun onKey(keyCode: Int, down: Boolean): Boolean {
        lastInput = System.currentTimeMillis()
        if (intro == Intro.ARMED) intro = Intro.NONE         // never leave a blank screen up
        if (down && intro == Intro.PLAYING) {               // any button skips the intro
            intro = Intro.NONE
            swallowKey = keyCode
            return true
        }
        if (down && ambient) {
            ambient = false
            swallowKey = keyCode
            return true
        }
        if (!down && swallowKey == keyCode) {
            swallowKey = null
            return true
        }
        return false
    }

    fun resetIdle() { lastInput = System.currentTimeMillis(); ambient = false }

    /** Music playing: ambient after 30 s idle on Home. Otherwise after 5 min. */
    fun checkIdle() {
        if (ambient || screen != Screen.HOME || sheet != null || privacySheet || allowSheet || musicSheet || weatherPicker ||
            vizSettingsOpen || updateDialog || watchSheet != null
        ) return
        val idle = System.currentTimeMillis() - lastInput
        val playing = nowPlaying.track?.playing == true
        if ((playing && idle >= 30_000) || idle >= 5 * 60_000) ambient = true
    }

    fun openNowPlayingApp() {
        val pkg = nowPlaying.track?.pkg ?: return
        val pm = context.packageManager
        (pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg))
            ?.let { start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    // ---- Tracker sign-in (Trakt, Simkl, MDBList, WeTrakr) ----------------------------------------

    /** Opens the Connect screen on the service picker. */
    fun startConnect() {
        sheet = null
        connectJob?.cancel()
        deviceCode = null
        editingClientId = false
        connectStatus = ""
        pickingService = true
        screen = Screen.CONNECT
    }

    /**
     * Picks the service and starts its sign-in. Only one is connected at a time: choosing a different one
     * signs out of the current one here (your history stays on that service).
     */
    fun chooseService(s: Service) {
        // Never sign out of the current service for one that can't sign in.
        if (!available(s)) { showToast("${s.title} aún no está disponible en esta versión de Chronos"); return }
        if (s == service && connected) { cancelConnect(); return } // already connected: nothing to do
        if (s != service) {
            tracker.disconnect()
            service = s
            prefs.edit().putString("tracker", s.id).apply()
            connected = false
            items = emptyList()
            VeilCache.items = emptyList()
            focused = null
            focusedIndex = 0
            lastLoad = 0
        }
        pickingService = false
        beginSignIn()
    }

    private fun beginSignIn() {
        val t = tracker
        val name = t.service.title
        editingClientId = false
        deviceCode = null
        screen = Screen.CONNECT
        if (!t.hasKeys) {
            connectStatus = ""
            if (t.service == Service.TRAKT) editClientId()
            else connectStatus = "$name aún no está disponible en esta versión de Chronos."
            return
        }
        connectStatus = "Obteniendo un código…"
        connectJob?.cancel()
        connectJob = scope.launch {
            try {
                val dc = withContext(Dispatchers.IO) { t.requestDeviceCode() }
                deviceCode = dc
                connectStatus = "Esperando tu aprobación…"
                var interval = dc.interval.coerceAtLeast(1)
                val end = System.currentTimeMillis() + dc.expiresIn * 1000L
                while (System.currentTimeMillis() < end) {
                    delay(interval * 1000L)
                    when (withContext(Dispatchers.IO) { runCatching { t.pollDeviceToken(dc) }.getOrDefault(Poll.PENDING) }) {
                        Poll.AUTHORIZED -> {
                            connected = true
                            deviceCode = null
                            screen = Screen.HOME
                            refreshWatching(force = true)
                            return@launch
                        }
                        Poll.SLOW_DOWN -> interval += 5
                        Poll.FAILED -> { connectStatus = "Se denegó el inicio de sesión o el código expiró. Pulsa Atrás e inténtalo de nuevo."; return@launch }
                        Poll.PENDING -> Unit
                    }
                }
                connectStatus = "El código expiró. Pulsa Atrás e inténtalo de nuevo."
            } catch (e: BadClientId) {
                if (t.service == Service.TRAKT) {
                    connectStatus = "Trakt no aceptó este ID de cliente. Revísalo e ingrésalo de nuevo."
                    editClientId()
                } else {
                    connectStatus = "$name no aceptó el ID de la app de Chronos. Repórtalo en GitHub."
                }
            } catch (e: Exception) {
                connectStatus = "No se pudo conectar con $name. Revisa la red e inténtalo de nuevo."
            }
        }
    }

    /** Back on the Connect screen: from a sign-in code to the picker, from the picker to Home. */
    fun connectBack() {
        if (pickingService) cancelConnect()
        else { connectJob?.cancel(); deviceCode = null; editingClientId = false; connectStatus = ""; pickingService = true }
    }

    /** Shows the client ID field (stops any sign-in in progress). */
    fun editClientId() {
        connectJob?.cancel()
        deviceCode = null
        editingClientId = true
    }

    /** Switches Trakt app (null: back to Veil's shared one), then starts sign-in with it. */
    fun saveClientId(id: String?) {
        trakt.setClientId(id)
        connected = false
        items = emptyList()
        focused = null
        focusedIndex = 0
        beginSignIn()
    }

    fun cancelConnect() {
        connectJob?.cancel()
        deviceCode = null
        editingClientId = false
        pickingService = true
        screen = Screen.HOME
    }

    fun disconnect() {
        tracker.disconnect()
        connected = false
        items = emptyList()
        focused = null
        focusedIndex = 0
    }

    // ---- Launching ----------------------------------------------------------------------------

    fun launch(app: AppEntry) = start(Intent(app.launch).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openSettings() = start(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun openAppInfo(app: AppEntry) = start(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    // ---- Which app plays Continue Watching (chosen once in the Veil menu) ----

    /** Apps that can open the exact episode/movie from an IMDb id. */
    enum class Player(val id: String, val title: String, val pkg: String) {
        NUVIO("nuvio", "Nuvio", NUVIO_PKG),
        STREMIO("stremio", "Stremio", STREMIO_PKG),
        NETFLIX("netflix", "Netflix", NETFLIX_PKG),
    }

    var player by mutableStateOf(Player.entries.firstOrNull { it.id == prefs.getString("player", null) } ?: Player.NUVIO)
        private set

    fun isInstalled(p: Player): Boolean =
        runCatching { context.packageManager.getPackageInfo(p.pkg, 0); true }.getOrDefault(false)

    fun choosePlayer(p: Player) {
        if (!isInstalled(p)) { dev.veil.launcher.ui.Sfx.error(); showToast("${p.title} no está instalado en esta TV"); return }
        player = p
        prefs.edit().putString("player", p.id).apply()
    }

    /** The chosen player, or another supported one if it was uninstalled. */
    private fun effectivePlayer(): Player =
        if (isInstalled(player)) player else Player.entries.firstOrNull { isInstalled(it) } ?: player

    /** Opens the item in the chosen player, straight to its streams. */
    fun open(item: WatchItem) {
        // Items that know how to open themselves (Netflix Watch Next): straight into Netflix, at that title.
        item.intentUri?.let { uri ->
            val i = runCatching { Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) }.getOrNull()
                ?.apply { selector = null; setPackage(NETFLIX_PKG); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            if (i == null || !start(i)) {
                context.packageManager.getLeanbackLaunchIntentForPackage(NETFLIX_PKG)?.let {
                    start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            return
        }
        when (effectivePlayer()) {
            Player.STREMIO -> openInStremio(item)
            Player.NETFLIX -> openInNetflix(item)
            else -> openInNuvio(item)
        }
    }

    /**
     * Opens Netflix on the title's search page (Netflix has no public id lookup from IMDb/TMDB). If the Netflix
     * app doesn't take that link, it just opens Netflix itself.
     */
    private fun openInNetflix(item: WatchItem) {
        val q = java.net.URLEncoder.encode(item.title, "UTF-8")
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.netflix.com/search?q=$q"))
            .setPackage(NETFLIX_PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!start(i)) {
            context.packageManager.getLeanbackLaunchIntentForPackage(NETFLIX_PKG)?.let {
                start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    /** stremio:///detail/{type}/{imdb}/{videoId}: the episode's (or movie's) stream list. */
    private fun openInStremio(item: WatchItem) {
        val imdb = item.imdb
        val uri = when {
            imdb == null -> null
            item.isMovie -> "stremio:///detail/movie/$imdb/$imdb"
            else -> "stremio:///detail/series/$imdb/$imdb:${item.season}:${item.episode}"
        }
        val i = uri?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)).setPackage(STREMIO_PKG).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        if (i == null || !start(i)) {
            context.packageManager.getLeanbackLaunchIntentForPackage(STREMIO_PKG)?.let {
                start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    /** Opens the item straight into Nuvio's stream picker, the same way Nuvio's own Watch Next cards do. */
    private fun openInNuvio(item: WatchItem) {
        val i = Intent(Intent.ACTION_MAIN)
            .setClassName(NUVIO, "$NUVIO.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val imdb = item.imdb
        if (imdb != null) {
            i.putExtra("contentId", imdb)
            i.putExtra("contentType", if (item.isMovie) "movie" else "series")
            i.putExtra("launchMode", "stream")
            i.putExtra("videoId", if (item.isMovie) imdb else "$imdb:${item.season}:${item.episode}")
            i.putExtra("name", item.title)
            if (!item.isMovie) {
                i.putExtra("season", item.season)
                i.putExtra("episode", item.episode)
                item.episodeTitle?.let { i.putExtra("episodeTitle", it) }
            }
            item.poster?.let { i.putExtra("poster", it) }
            item.thumb?.let { i.putExtra("backdrop", it) }
            item.logo?.let { i.putExtra("logo", it) }
        }
        if (!start(i)) {
            context.packageManager.getLeanbackLaunchIntentForPackage(NUVIO)?.let {
                start(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private fun start(intent: Intent): Boolean = try {
        context.startActivity(intent); true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    companion object {
        const val NUVIO = "com.nuvio.tv"
        const val NUVIO_PKG = NUVIO
        const val STREMIO_PKG = "com.stremio.one"
        const val NETFLIX_PKG = "com.netflix.ninja"
        val DEFAULT_PINS = listOf(
            "io.gh.reisxd.tizentube.cobalt",
            NUVIO,
            "com.spotify.tv.android",
        )
    }
}
