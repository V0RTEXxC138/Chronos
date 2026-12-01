package dev.veil.launcher.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Interface language. The interface is written in Spanish; for English each text is translated when it is shown
 * ([I18n.tr]) using the table below. Texts that are not in the table are shown as they are (in Spanish).
 */
object Lang {
    /** True = English. Saved by LauncherState. */
    var en by mutableStateOf(false)
}

/** One translation: the Spanish text as pieces around its placeholders, and the English as text pieces and indexes of those. */
internal class E(val es: Array<String>, val en: Array<out Any>)

internal object I18n {
    private class Rule(val re: Regex, val en: Array<out Any>, val size: Int)

    private val rules: List<Rule> by lazy {
        TABLE.map { e ->
            val b = StringBuilder()
            // Words must match whole (so "hoy" never changes the middle of another word).
            if (e.es.first().firstOrNull()?.isLetter() == true) b.append("(?<!\\p{L})")
            e.es.forEachIndexed { i, p ->
                b.append(Regex.escape(p))
                if (i < e.es.size - 1) b.append(if (i == e.es.size - 2 && e.es.last().isEmpty()) "(.+)" else "(.+?)")
            }
            if (e.es.last().lastOrNull()?.isLetter() == true) b.append("(?!\\p{L})")
            Rule(Regex(b.toString()), e.en, e.es.sumOf { it.length })
        }.sortedByDescending { it.size }
    }

    private val cache = HashMap<String, String>()

    /** [s] in English (when the language is English); otherwise unchanged. */
    fun tr(s: String): String {
        if (!Lang.en || s.length < 2) return s
        // On/off toggles in the menu: "Sonidos de la interfaz: sí".
        if (s.endsWith(": sí")) return tr(s.dropLast(4)) + ": on"
        if (s.endsWith(": no")) return tr(s.dropLast(4)) + ": off"
        cache[s]?.let { return it }
        val saved = ArrayList<String>()
        val work = translate(s, saved)
        // Markers can sit inside saved English (a placeholder holding an earlier match), so resolve a few levels.
        val marker = Regex("\uE000(\\d+)\uE001")
        var result = work
        repeat(6) { if (marker.containsMatchIn(result)) result = marker.replace(result) { saved[it.groupValues[1].toInt()] } }
        if (cache.size > 800) cache.clear()
        cache[s] = result
        return result
    }

    /** Replaces every Spanish piece of [s] with a marker; the English goes into [saved] (so it is never matched again). */
    private fun translate(s: String, saved: ArrayList<String>): String {
        fun keep(text: String): String { saved += text; return "\uE000${saved.size - 1}\uE001" }
        // "T2 E5" -> "S2 E5" and "3 de 12" -> "3 of 12".
        var work = Regex("\\bT(\\d+) E(\\d+)").replace(s) { keep("S${it.groupValues[1]} E${it.groupValues[2]}") }
        work = Regex("\\b(\\d+) de (\\d+)\\b").replace(work) { keep("${it.groupValues[1]} of ${it.groupValues[2]}") }
        for (r in rules) {
            if (!r.re.containsMatchIn(work)) continue
            work = r.re.replace(work) { m ->
                val out = StringBuilder()
                for (part in r.en) when (part) {
                    is Int -> out.append(translate(m.groupValues[part + 1], saved))
                    else -> out.append(part.toString())
                }
                keep(out.toString())
            }
        }
        return work
    }
}

/** Translates [s] to the current language. For texts that do not go straight into Text(). */
fun tr(s: String): String = I18n.tr(s)

/** A "New episodes" entry, formatted in the current language. */
data class NewsItem(val title: String, val season: Int, val episode: Int, val days: Int, val upcoming: Boolean, val airDay: String) {
    val order: Int get() = if (upcoming) days else 1000 - days
    val text: String
        get() {
            val en = Lang.en
            val ep = (if (en) "S" else "T") + season + " E" + episode
            val whenText = when {
                upcoming && days <= 0 -> if (en) "today" else "hoy"
                upcoming && days == 1 -> if (en) "tomorrow" else "mañana"
                upcoming && days <= 14 -> if (en) "in $days days" else "en $days días"
                upcoming -> airDay
                else -> if (en) "aired ${-days} days ago" else "estrenado hace ${-days} días"
            }
            return "$title $ep · $whenText"
        }
}

private val TABLE = arrayOf(
    E(arrayOf("No se pudo conectar con ",""), arrayOf<Any>("Couldn't reach ",0)),
    E(arrayOf("Falló el bloqueo de anuncios, se apagó"), arrayOf("Ad blocking failed, turned off")),
    E(arrayOf(""," marcado como visto"), arrayOf<Any>("Marked ",0," as watched")),
    E(arrayOf(""," quitado de Continuar viendo"), arrayOf<Any>("Removed ",0," from Continue Watching")),
    E(arrayOf("No se pudo conectar con ",". No se cambió nada"), arrayOf<Any>("Couldn't reach ",0,". Nothing was changed")),
    E(arrayOf(""," aún no está disponible en esta versión de Chronos"), arrayOf<Any>(0," isn't set up in this version of Chronos yet")),
    E(arrayOf(""," aún no está disponible en esta versión de Chronos."), arrayOf<Any>(0," isn't set up in this version of Chronos yet.")),
    E(arrayOf("Obteniendo un código…"), arrayOf("Getting a code…")),
    E(arrayOf("Esperando tu aprobación…"), arrayOf("Waiting for you to approve…")),
    E(arrayOf("Se denegó el inicio de sesión o el código expiró. Pulsa Atrás e inténtalo de nuevo."), arrayOf("Sign-in was denied or the code expired. Press Back and try again.")),
    E(arrayOf("El código expiró. Pulsa Atrás e inténtalo de nuevo."), arrayOf("The code expired. Press Back and try again.")),
    E(arrayOf("Trakt no aceptó este ID de cliente. Revísalo e ingrésalo de nuevo."), arrayOf("Trakt didn't accept this client ID. Check it and enter it again.")),
    E(arrayOf(""," no aceptó el ID de la app de Chronos. Repórtalo en GitHub."), arrayOf<Any>(0," didn't accept Chronos's app ID. Please report this on GitHub.")),
    E(arrayOf("No se pudo conectar con ",". Revisa la red e inténtalo de nuevo."), arrayOf<Any>("Couldn't reach ",0,". Check the network and try again.")),
    E(arrayOf(""," no está instalado en esta TV"), arrayOf<Any>(0," isn't installed on this TV")),
    E(arrayOf("Sin título"), arrayOf("Untitled")),
    E(arrayOf("El rastreador más usado. Nuvio se sincroniza con él."), arrayOf("The most widely used tracker. Nuvio syncs to it.")),
    E(arrayOf("Registra series, anime y películas, con API gratuita."), arrayOf("Tracks TV, anime and movies, with a free API.")),
    E(arrayOf("Listas, calificaciones y Siguiente, popular entre usuarios de Stremio."), arrayOf("Lists, ratings and Up Next, popular with Stremio users.")),
    E(arrayOf("Un rastreador más nuevo de películas, series y anime, con lado social."), arrayOf("A newer tracker for movies, shows and anime, with a social side.")),
    E(arrayOf(""," rechazó el ID de cliente"), arrayOf<Any>(0," rejected the client ID")),
    E(arrayOf("WeTrakr: demasiados códigos desde esta red, espera 15 minutos"), arrayOf("WeTrakr: too many codes from this network, wait 15 minutes")),
    E(arrayOf("Película"), arrayOf("Movie")),
    E(arrayOf("Temporada "," · Episodio ",""), arrayOf<Any>("Season ",0," · Episode ",1)),
    E(arrayOf("","% visto"), arrayOf<Any>(0,"% watched")),
    E(arrayOf("quedan "," h "," min"), arrayOf<Any>(0," h ",1," min left")),
    E(arrayOf("quedan "," min"), arrayOf<Any>(0," min left")),
    E(arrayOf("Escudo Chronos apagado"), arrayOf("Chronos Shield is off")),
    E(arrayOf("Escudo Chronos · "," rastreadores bloqueados esta semana"), arrayOf<Any>("Chronos Shield · ",0," trackers blocked this week")),
    E(arrayOf("Escudo Chronos activo"), arrayOf("Chronos Shield is up")),
    E(arrayOf("Escudo Chronos · "," rastreadores bloqueados hoy"), arrayOf<Any>("Chronos Shield · ",0," trackers blocked today")),
    E(arrayOf("REPRODUCIENDO"), arrayOf("NOW PLAYING")),
    E(arrayOf("EN PAUSA"), arrayOf("PAUSED")),
    E(arrayOf("SIGUIENTE"), arrayOf("UP NEXT")),
    E(arrayOf("CONTINUAR"), arrayOf("CONTINUE")),
    E(arrayOf("Privado por diseño."), arrayOf("Private by design.")),
    E(arrayOf("Ajustes"), arrayOf("Settings")),
    E(arrayOf("DNS cifrado · DNS sobre TLS"), arrayOf("Encrypted DNS · DNS-over-TLS")),
    E(arrayOf("ACTIVO"), arrayOf("ACTIVE")),
    E(arrayOf("APAGADO"), arrayOf("OFF")),
    E(arrayOf("Tomando un respiro."), arrayOf("Taking a breather.")),
    E(arrayOf("El escudo está caído."), arrayOf("The shield is down.")),
    E(arrayOf("El escudo de Chronos está activo."), arrayOf("Chronos Shield is up.")),
    E(arrayOf("Todo tranquilo. No se ha colado nada."), arrayOf("All quiet. Nothing's slipped through.")),
    E(arrayOf("1 rastreador detenido en la puerta."), arrayOf("1 tracker stopped at the door.")),
    E(arrayOf(""," rastreadores detenidos en la puerta."), arrayOf<Any>(0," trackers stopped at the door.")),
    E(arrayOf("Cada consulta que hace tu TV se cifra y se filtra antes de salir de casa. Los anuncios y rastreadores nunca reciben respuesta."), arrayOf("Every lookup your TV makes is encrypted and filtered before it leaves the house. Ads and trackers never get an answer.")),
    E(arrayOf("El bloqueo de anuncios está en pausa y se reactiva solo a las "," ("," min). Pulsa OK para reactivarlo ya."), arrayOf<Any>("Ad blocking is paused and raises itself again at ",0," (",1," min). Press OK to bring it back now.")),
    E(arrayOf("Las consultas usan el DNS predeterminado de tu red, así que pasan anuncios y rastreadores. Pulsa OK para levantar el escudo."), arrayOf("Lookups go through your network's default DNS, so ads and trackers get through. Press OK to raise the shield.")),
    E(arrayOf("Bloqueados"), arrayOf("Blocked")),
    E(arrayOf("Consultas"), arrayOf("Lookups")),
    E(arrayOf("% bloqueado"), arrayOf("Blocked %")),
    E(arrayOf("MÁS BLOQUEADOS · 24 H"), arrayOf("MOST BLOCKED · 24 H")),
    E(arrayOf("","% de consultas cifradas en las últimas 24 horas"), arrayOf<Any>(0,"% of lookups encrypted in the last 24 hours")),
    E(arrayOf("ESTA SEMANA"), arrayOf("THIS WEEK")),
    E(arrayOf("Principal: ",""), arrayOf<Any>("Top: ",0)),
    E(arrayOf("OK para apagar  ·  Mantén OK para pausar"), arrayOf("OK to turn off  ·  Hold OK to pause")),
    E(arrayOf("OK para reanudar ya  ·  Mantén OK para ver opciones"), arrayOf("OK to resume now  ·  Hold OK for options")),
    E(arrayOf("OK para encender  ·  Mantén OK para ver opciones"), arrayOf("OK to turn on  ·  Hold OK for options")),
    E(arrayOf("Pausa"), arrayOf("Pause")),
    E(arrayOf("Reproducir"), arrayOf("Play")),
    E(arrayOf("Sin anuncios · Sin rastreo"), arrayOf("No ads · No tracking")),
    E(arrayOf("Comprobando…"), arrayOf("Checking…")),
    E(arrayOf("Sin anuncios · Sin rastreo · "," bloqueados"), arrayOf<Any>("No ads · No tracking · ",0," blocked")),
    E(arrayOf("Bloqueo de anuncios en pausa · "," min"), arrayOf<Any>("Ad blocking paused · ",0," min")),
    E(arrayOf("Bloqueo de anuncios apagado"), arrayOf("Ad blocking off")),
    E(arrayOf("Todas las apps"), arrayOf("All apps")),
    E(arrayOf("CONECTAR ",""), arrayOf<Any>("CONNECT ",0)),
    E(arrayOf("Muestra lo que estás viendo"), arrayOf("Show what you're watching")),
    E(arrayOf("Escanea con tu teléfono"), arrayOf("Scan with your phone")),
    E(arrayOf("O en tu teléfono o computadora, ve a"), arrayOf("Or on your phone or computer, go to")),
    E(arrayOf("e ingresa este código"), arrayOf("and enter this code")),
    E(arrayOf("Cambiar tu app de Trakt"), arrayOf("Change your Trakt app")),
    E(arrayOf("Usar tu propia app de Trakt"), arrayOf("Use your own Trakt app")),
    E(arrayOf("Pulsa Atrás para elegir otro servicio"), arrayOf("Press Back to pick another service")),
    E(arrayOf("CONECTAR UN RASTREADOR"), arrayOf("CONNECT A TRACKER")),
    E(arrayOf("¿Dónde registras lo que ves?"), arrayOf("Where do you track what you watch?")),
    E(arrayOf("Chronos muestra tu Continuar viendo desde un servicio. Tu historial se queda allí."), arrayOf("Chronos shows your Continue Watching from one service. Your history stays there.")),
    E(arrayOf("Pulsa Atrás para cancelar"), arrayOf("Press Back to cancel")),
    E(arrayOf("Conectado"), arrayOf("Connected")),
    E(arrayOf("Aún no disponible"), arrayOf("Not available yet")),
    E(arrayOf("Eso no parece un ID de cliente. Es un código largo de letras y números."), arrayOf("That doesn't look like a client ID. It's a long code of letters and numbers.")),
    E(arrayOf("Pega o escribe el ID de cliente de tu propia app de Trakt."), arrayOf("Paste or type the Client ID of your own Trakt app.")),
    E(arrayOf("Crea una en trakt.tv/oauth/applications, URI de redirección urn:ietf:wg:oauth:2.0:oob"), arrayOf("Make one at trakt.tv/oauth/applications, redirect URI urn:ietf:wg:oauth:2.0:oob")),
    E(arrayOf("ID de cliente de Trakt"), arrayOf("Trakt Client ID")),
    E(arrayOf("Guardar y conectar"), arrayOf("Save and connect")),
    E(arrayOf("Usar la app de Trakt de Chronos"), arrayOf("Use Chronos's Trakt app")),
    E(arrayOf(""," conectado · Desconectar"), arrayOf<Any>(0," connected · Disconnect")),
    E(arrayOf("Conectar un rastreador"), arrayOf("Connect a tracker")),
    E(arrayOf("Fijadas"), arrayOf("Pinned")),
    E(arrayOf("PRIVADO POR DISEÑO"), arrayOf("PRIVATE BY DESIGN")),
    E(arrayOf("Bienvenido de nuevo"), arrayOf("Welcome back")),
    E(arrayOf("Bienvenido a Chronos"), arrayOf("Welcome to Chronos")),
    E(arrayOf("Tus series aparecerán aquí."), arrayOf("Your shows will appear here.")),
    E(arrayOf("Sin anuncios. Sin rastreo. Solo lo tuyo."), arrayOf("No ads. No tracking. Just your stuff.")),
    E(arrayOf("EPISODIO NUEVO"), arrayOf("NEW EPISODE")),
    E(arrayOf(" · termina a las ",""), arrayOf<Any>(" · done by ",0)),
    E(arrayOf(""," · termina a las ",""), arrayOf<Any>(0," · done by ",1)),
    E(arrayOf("Continuar viendo"), arrayOf("Continue watching")),
    E(arrayOf("·  Esta noche · unos "," para ponerte al día"), arrayOf<Any>("·  Tonight · about ",0," to catch up")),
    E(arrayOf("Trakt, Simkl, MDBList o WeTrakr: muestra lo que estás viendo"), arrayOf("Trakt, Simkl, MDBList or WeTrakr: show what you're watching")),
    E(arrayOf("Cargando…"), arrayOf("Loading…")),
    E(arrayOf("Nada en progreso"), arrayOf("Nothing in progress")),
    E(arrayOf("Obteniendo de ",""), arrayOf<Any>("Fetching from ",0)),
    E(arrayOf("Empieza algo en ",""), arrayOf<Any>("Start something in ",0)),
    E(arrayOf("NUEVO"), arrayOf("NEW")),
    E(arrayOf("Feliz Año Nuevo"), arrayOf("Happy New Year")),
    E(arrayOf("AÑO NUEVO EN"), arrayOf("NEW YEAR IN")),
    E(arrayOf("Brasa"), arrayOf("Ember")),
    E(arrayOf("Bruma"), arrayOf("Haze")),
    E(arrayOf("Glaciar"), arrayOf("Glacier")),
    E(arrayOf("Flor"), arrayOf("Bloom")),
    E(arrayOf("Dorado"), arrayOf("Gilded")),
    E(arrayOf("Pausar 15 minutos"), arrayOf("Pause 15 minutes")),
    E(arrayOf("Pausar 1 hora"), arrayOf("Pause 1 hour")),
    E(arrayOf("Apagar"), arrayOf("Turn off")),
    E(arrayOf("Reanudar ya"), arrayOf("Resume now")),
    E(arrayOf("Pausar 1 hora desde ahora"), arrayOf("Pause 1 hour from now")),
    E(arrayOf("Encender"), arrayOf("Turn on")),
    E(arrayOf("Bloqueo de anuncios · ",""), arrayOf<Any>("Ad blocking · ",0)),
    E(arrayOf("Marcar como visto"), arrayOf("Mark as watched")),
    E(arrayOf("Quitar de Continuar viendo"), arrayOf("Remove from Continue Watching")),
    E(arrayOf("Abrir ",""), arrayOf<Any>("Open ",0)),
    E(arrayOf("Reproduciendo ahora"), arrayOf("Now playing")),
    E(arrayOf("Abrir"), arrayOf("Open")),
    E(arrayOf("Mover a la izquierda"), arrayOf("Move left")),
    E(arrayOf("Mover a la derecha"), arrayOf("Move right")),
    E(arrayOf("Quitar de Inicio"), arrayOf("Unpin from Home")),
    E(arrayOf("Fijar en Inicio"), arrayOf("Pin to Home")),
    E(arrayOf("Info de la app"), arrayOf("App info")),
    E(arrayOf("Menú"), arrayOf("Menu")),
    E(arrayOf("Privado por diseño · sin anuncios · sin rastreo"), arrayOf("Private by design · no ads · no tracking")),
    E(arrayOf("Actualización disponible"), arrayOf("Update available")),
    E(arrayOf(""," · OK para ver detalles"), arrayOf<Any>(0," · OK for details")),
    E(arrayOf("Iniciar Chronos Ambient"), arrayOf("Start Chronos Ambient")),
    E(arrayOf("Protector de pantalla y modo música"), arrayOf("Screensaver & music mode")),
    E(arrayOf("REPRODUCIR SERIES CON"), arrayOf("PLAY SHOWS WITH")),
    E(arrayOf(""," (no instalado)"), arrayOf<Any>(0," (not installed)")),
    E(arrayOf("MODO MÚSICA"), arrayOf("MUSIC MODE")),
    E(arrayOf("Visualizador"), arrayOf("Visualizer")),
    E(arrayOf("Visualizador (no compatible con esta TV)"), arrayOf("Visualizer (not supported on this TV)")),
    E(arrayOf("Visualizador (sin acceso al audio)"), arrayOf("Visualizer (no audio access)")),
    E(arrayOf("Letras: "), arrayOf("Lyrics: ")),
    E(arrayOf("Letras sincronizadas junto a la portada"), arrayOf("Synced lyrics next to the album art")),
    E(arrayOf("Ajustes del visualizador"), arrayOf("Visualizer settings")),
    E(arrayOf("Sensibilidad, movimiento, estelas… con vista previa en vivo"), arrayOf("Sensitivity, motion, trails… with live preview")),
    E(arrayOf("TEMA"), arrayOf("THEME")),
    E(arrayOf("· activo"), arrayOf("· active")),
    E(arrayOf("Colores de la portada: "), arrayOf("Colours from artwork: ")),
    E(arrayOf("El acento brilla con los colores de la serie que estás viendo"), arrayOf("The accent glows in the colours of the show you're on")),
    E(arrayOf("CLIMA"), arrayOf("WEATHER")),
    E(arrayOf("Sin ubicación"), arrayOf("No location set")),
    E(arrayOf("","° ahora · "), arrayOf<Any>(0,"° now · ")),
    E(arrayOf("Cambiar ubicación"), arrayOf("Change location")),
    E(arrayOf("SONIDOS Y TEMPORADA"), arrayOf("SOUNDS & SEASONAL")),
    E(arrayOf("Sonidos de la interfaz: "), arrayOf("Interface sounds: ")),
    E(arrayOf("Clics suaves y campanillas al moverte"), arrayOf("Soft ticks and chimes as you move around")),
    E(arrayOf("Detalles de temporada: "), arrayOf("Seasonal touches: ")),
    E(arrayOf("Nieve en diciembre, cuenta regresiva de Año Nuevo… en Ambient"), arrayOf("Snow in December, New Year countdown… in Ambient")),
    E(arrayOf("ACTUALIZACIONES"), arrayOf("UPDATES")),
    E(arrayOf("Buscar actualizaciones: "), arrayOf("Check for updates: ")),
    E(arrayOf("Una vez al día, pregunta a GitHub si hay un Chronos más nuevo. No se envía nada tuyo"), arrayOf("Once a day, asks GitHub if a newer Chronos is out. Nothing about you is sent")),
    E(arrayOf("Atrás para cerrar"), arrayOf("Back to close")),
    E(arrayOf("hoy"), arrayOf("today")),
    E(arrayOf("ayer"), arrayOf("yesterday")),
    E(arrayOf("hace "," días"), arrayOf<Any>(0," days ago")),
    E(arrayOf("hace "," semanas"), arrayOf<Any>(0," weeks ago")),
    E(arrayOf("Activo"), arrayOf("Active")),
    E(arrayOf("ACTUALIZACIÓN DISPONIBLE"), arrayOf("UPDATE AVAILABLE")),
    E(arrayOf("Hay un Chronos más nuevo"), arrayOf("A newer Chronos is out")),
    E(arrayOf("Publicado ",". El tuyo es del ","."), arrayOf<Any>("Published ",0,". Yours is from ",1,".")),
    E(arrayOf("NOVEDADES"), arrayOf("WHAT'S NEW")),
    E(arrayOf("CÓMO ACTUALIZAR"), arrayOf("HOW TO UPDATE")),
    E(arrayOf("Pide a tu agente de IA que \"actualice Chronos\" en la computadora desde la que lo instalaste. Sigue los pasos de "), arrayOf("Ask your AI agent to \"update Chronos\" on the computer you installed it from. It follows the ")),
    E(arrayOf("\"Actualizar Chronos\" en AGENT_INSTALL.md. Tus ajustes y tu inicio de sesión se conservan."), arrayOf("Updating Chronos steps in AGENT_INSTALL.md. Your settings and sign-in stay as they are.")),
    E(arrayOf("Recordármelo luego"), arrayOf("Remind me later")),
    E(arrayOf("Ocultar hasta la próxima actualización"), arrayOf("Hide until the next update")),
    E(arrayOf("Ubicación del clima"), arrayOf("Weather location")),
    E(arrayOf("Escribe o di una ciudad…"), arrayOf("Type or say a city…")),
    E(arrayOf("Buscando…"), arrayOf("Searching…")),
    E(arrayOf("Usar la predeterminada"), arrayOf("Use default")),
    E(arrayOf("Pon música para verlo reaccionar. Izquierda/Derecha ajusta un control · Atrás para cerrar."), arrayOf("Play some music to see it react. Left/Right adjusts a slider · Back to close.")),
    E(arrayOf("Sensibilidad"), arrayOf("Sensitivity")),
    E(arrayOf("Qué tanto reacciona al ritmo"), arrayOf("How strongly it reacts to the beat")),
    E(arrayOf("Movimiento"), arrayOf("Motion")),
    E(arrayOf("Velocidad general"), arrayOf("Overall speed")),
    E(arrayOf("Estelas"), arrayOf("Trails")),
    E(arrayOf("Cuánto persiste la imagen"), arrayOf("How long the image lingers")),
    E(arrayOf("Resplandor"), arrayOf("Glow")),
    E(arrayOf("Brillo suave alrededor de las partes claras"), arrayOf("Soft bloom around bright parts")),
    E(arrayOf("Brillo"), arrayOf("Brightness")),
    E(arrayOf("Qué tan brillantes pueden ser las partes más claras"), arrayOf("How bright the brightest parts can get")),
    E(arrayOf("Tinte del tema"), arrayOf("Theme tint")),
    E(arrayOf("Cuánto se mezcla el color de tu tema"), arrayOf("How much your theme colour is blended in")),
    E(arrayOf("Tiempo por preajuste"), arrayOf("Preset time")),
    E(arrayOf("Cuánto dura cada preajuste"), arrayOf("How long each preset plays")),
    E(arrayOf("Pantalla limpia"), arrayOf("Clean screen")),
    E(arrayOf("Oculta texto e iconos; se muestran 5 s al empezar una canción"), arrayOf("Hide all text & icons; they show for 5 s when a song starts")),
    E(arrayOf("Letras"), arrayOf("Lyrics")),
    E(arrayOf("Letras sincronizadas sobre los visuales, también con Pantalla limpia"), arrayOf("Synced lyrics over the visuals, also with Clean screen")),
    E(arrayOf("Siguiente preajuste"), arrayOf("Next preset")),
    E(arrayOf("Restablecer valores"), arrayOf("Reset to defaults")),
    E(arrayOf("Proveedor: "), arrayOf("Provider: ")),
    E(arrayOf("No se pudo cambiar ",""), arrayOf<Any>("Couldn't change ",0)),
    E(arrayOf("Permitido: ",""), arrayOf<Any>("Allowed: ",0)),
    E(arrayOf("Excepción quitada: ",""), arrayOf<Any>("Exception removed: ",0)),
    E(arrayOf("Permitir "), arrayOf("Allow ")),
    E(arrayOf("Quitar excepción: "), arrayOf("Remove exception: ")),
    E(arrayOf("Excepciones del bloqueo"), arrayOf("Blocking exceptions")),
    E(arrayOf("Excepciones"), arrayOf("Exceptions")),
    E(arrayOf("Nada bloqueado hace poco"), arrayOf("Nothing blocked recently")),
    E(arrayOf("Bloqueo de anuncios · "), arrayOf("Ad blocking · ")),
    E(arrayOf("Novedades"), arrayOf("New episodes")),
    E(arrayOf("Ahora: "), arrayOf("Now: ")),
    E(arrayOf("sin definir"), arrayOf("not set")),
    E(arrayOf("Publicado ",". Tienes la versión ","."), arrayOf<Any>("Published ",0,". You have version ",1,".")),
    E(arrayOf("Escanea el código con tu teléfono para bajar el APK nuevo. Instálalo encima del actual con \"adb install -r Chronos.apk\" (no hace falta desinstalar), o pide a tu agente de IA que lo haga. Tus ajustes y tu inicio de sesión se conservan."), arrayOf("Scan the code with your phone to download the new APK. Install it over the current one with \"adb install -r Chronos.apk\" (no need to uninstall), or ask your AI agent to do it. Your settings and sign-in are kept.")),
    E(arrayOf("Idioma: "), arrayOf("Language: ")),
    E(arrayOf("Atrás para cancelar"), arrayOf("Back to cancel")),
    E(arrayOf("Chronos "," disponible"), arrayOf<Any>("Chronos ",0," available")),
    E(arrayOf("Tienes la versión ",". Se instala encima y conserva tus ajustes."), arrayOf<Any>("You have version ",0,". It installs over the current one and keeps your settings.")),
    E(arrayOf("Actualizar ahora"), arrayOf("Update now")),
    E(arrayOf("Luego"), arrayOf("Later")),
    E(arrayOf("Instalar"), arrayOf("Install")),
    E(arrayOf("Reintentar"), arrayOf("Retry")),
    E(arrayOf("Descargando… ","%"), arrayOf<Any>("Downloading… ",0,"%")),
    E(arrayOf("Esta versión no trae un APK para descargar. Usa el código QR."), arrayOf("This version has no APK to download. Use the QR code.")),
    E(arrayOf("El archivo descargado no es una versión válida de Chronos."), arrayOf("The downloaded file is not a valid Chronos version.")),
    E(arrayOf("No se pudo descargar la actualización. Revisa la red e inténtalo de nuevo."), arrayOf("Couldn't download the update. Check the network and try again.")),
    E(arrayOf("Activa «Instalar apps desconocidas» para Chronos y pulsa Instalar otra vez."), arrayOf("Turn on \"Install unknown apps\" for Chronos and press Install again.")),
    E(arrayOf("No se pudo abrir el instalador. Instala el APK con: adb install -r Chronos.apk"), arrayOf("Couldn't open the installer. Install the APK with: adb install -r Chronos.apk")),
    E(arrayOf("Pulsa «Actualizar ahora» para descargarla e instalarla aquí mismo, o escanea el código con tu teléfono. Se instala encima de la actual (no hace falta desinstalar) y tus ajustes y tu inicio de sesión se conservan."), arrayOf("Press \"Update now\" to download and install it right here, or scan the code with your phone. It installs over the current version (no need to uninstall) and your settings and sign-in are kept.")),
    E(arrayOf("Netflix no se puede leer"), arrayOf("Netflix can't be read")),
    E(arrayOf("Tu TV no deja leer Netflix. Chronos recordará lo que veas desde ahora. Pulsa para abrir Netflix"), arrayOf("Your TV doesn't let apps read Netflix. Chronos will remember what you watch from now on. Press to open Netflix")),
    E(arrayOf("Netflix no está instalado en esta TV"), arrayOf("Netflix isn't installed on this TV")),
)
