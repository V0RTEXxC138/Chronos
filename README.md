# Chronos

[English](README.en.md)

> Chronos es un fork de [Veil](https://github.com/trbrnt/Veil) de trbrnt, con la misma licencia GPL-3.0. Cambios: renombrado; más fuentes de letras (NetEase, lyrics.ovh) como respaldo de LRCLIB; Netflix como fuente y reproductor de Continuar viendo; interfaz en español; chequeo de actualizaciones apagado por defecto; APK compilado con GitHub Actions.

**Una pantalla de inicio tranquila y privada para Android TV.** Chronos reemplaza la pantalla de inicio de tu TV por una
limpia y cinematográfica: ilustraciones grandes, lo que estás viendo, tus apps y nada más. Sin anuncios, sin
"recomendado para ti", sin rastreo.

![Inicio](screenshots/01-home.png)

| | |
|---|---|
| ![Colores de la ilustración](screenshots/02-home-colours-from-artwork.png) | ![Logos de los títulos](screenshots/03-home-title-logo.png) |
| ![Panel de privacidad](screenshots/04-privacy-panel-nextdns.png) | ![Menú de Chronos](screenshots/05-veil-menu.png) |
| ![Letras sincronizadas](screenshots/07-music-synced-lyrics.png) | ![Letras palabra por palabra](screenshots/08-music-word-by-word-lyrics.png) |
| ![Visualizador](screenshots/10-visualizer-1.png) | ![Ajustes del visualizador](screenshots/09-visualizer-settings.png) |

Más en [`screenshots/`](screenshots). *(Las capturas son de Veil, en inglés.)*

> **Instalación:** Chronos se compila desde el código con *tus propias* claves de API. La forma más fácil es darle este
> repositorio a un agente de programación con IA (por ejemplo Claude Code) y pedirle que siga
> **[`AGENT_INSTALL.md`](AGENT_INSTALL.md)**. Revisa tu TV, te pide tus claves, respalda tus ajustes
> y te pide confirmación antes de cambiar nada.

## Qué incluye

- **Inicio**: ilustración a pantalla completa de la serie o película en la que estás, con el logo de su título y un
  paneo y zoom lentos. El color de acento sigue a la ilustración. Filas de **Continuar viendo** (desde tu cuenta de **Trakt**,
  **Simkl**, **MDBList** o **WeTrakr**, a tu elección; abre el episodio en **Nuvio** o **Stremio**, listo para reproducir, o en **Netflix**, que se abre en la búsqueda del título) y de tus
  **apps** (fíjalas y reordénalas). Reloj y clima arriba.
  Si la TV lo permite, los títulos que ya empezaste en Netflix también aparecen en la fila, con su propio progreso.
- **Botón de privacidad**: un interruptor para bloquear anuncios y rastreadores en todo el sistema con DNS cifrado (NextDNS si
  lo tienes, si no AdGuard DNS), con "pausar 15 minutos / 1 hora" para los sitios que fallen. Con NextDNS
  además muestra cuántos rastreadores bloqueó.
- **Chronos Ambient** (protector de pantalla): una presentación lenta de ilustraciones. Mientras suena música (Spotify, etc.) muestra
  la portada del álbum con **letras sincronizadas** (LRCLIB y, si no las tiene, NetEase y lyrics.ovh), o un **visualizador de música** a pantalla completa
  que distingue el bombo, la caja, los platillos y las voces, se engancha al tempo y pulsa con el ritmo.
- **Temas**, colores tomados de la ilustración, tarjetas de cristal que atrapan la luz, sonidos suaves de interfaz, detalles de
  temporada (nieve en diciembre) y una intro de bienvenida cuando la TV se enciende.
- **Se adapta a cualquier pantalla**: 16:9, 4:3, 16:10, ultra ancha, o TVs que muestran la interfaz a 720p, 1080p o 4K. Todo se
  escala para que nada quede cortado ni diminuto, y el visualizador se dibuja con la proporción real de la pantalla.
- **Pensado para TVs con poco hardware**: todo lo pesado está pre-renderizado y se midió en un dispositivo real.

## Requisitos

- Una Android TV o Google TV con **Android 9 o superior**, controlable por ADB (opciones de desarrollador).
- Una computadora (Windows, macOS o Linux) con JDK 17 y las herramientas de línea de comandos del SDK de Android. Gradle
  viene con el repositorio (`source/gradlew`).
- **Tus propias claves de API gratuitas** (el repositorio no trae ninguna, salvo las apps de rastreo compartidas de Chronos):

| Clave | Para qué | Dónde |
|---|---|---|
| Clave de API de TMDB | Ilustraciones y logos de títulos (**obligatoria**) | themoviedb.org → Settings → API |
| ID de cliente de Trakt / Simkl / MDBList / WeTrakr | No hace falta: las apps compartidas de Chronos ya vienen integradas. Opcional, para usar las tuyas | trakt.tv/oauth/applications, simkl.com/settings/developer, mdblist.com/developer, wetrakr.com/profile/settings/api |
| Perfil y clave de API de NextDNS | Bloqueo con NextDNS y contador de bloqueados (opcional) | my.nextdns.io |

Las claves van en `source/keys.properties` (copia `keys.properties.example`), que git ignora. Continuar
viendo funciona sin configurar nada gracias a las apps de rastreo compartidas de Chronos (`source/trakt.properties`,
`simkl.properties`, `mdblist.properties` y `wetrakr.properties`, públicas a propósito: las apps de inicio de sesión en TV no tienen secreto). Tu
*cuenta* nunca se guarda en la app: en la pantalla **Conectar** eliges Trakt, Simkl, MDBList o WeTrakr e inicias sesión
desde tu teléfono escaneando un código QR (o escribiendo un código corto), como en cualquier app de TV. Solo hay un rastreador conectado a la
vez. Para usar tu propia app de Trakt, elige **Usar tu propia app de Trakt** en la pantalla de conexión de Trakt e
ingresa su ID de cliente con el control remoto, o define `TRAKT_CLIENT_ID` en `keys.properties` (igual con
`SIMKL_CLIENT_ID` / `MDBLIST_CLIENT_ID` / `WETRAKR_CLIENT_ID`).

La app que abre tus series se elige una sola vez en el menú de Chronos (**Reproducir series con**: Nuvio, Stremio o Netflix). Nuvio y Stremio
abren el episodio exacto, listo para elegir una fuente.

## Descargar el APK (Releases)

Cada vez que se sube código de la app a `main`, GitHub compila Chronos y publica el APK en
**[Releases](../../releases/latest)** (`Chronos.apk`). No necesitas JDK ni el SDK de Android.

**Primera vez:** descarga `Chronos.apk` e instálalo siguiendo [`AGENT_INSTALL.md`](AGENT_INSTALL.md) (permisos, pantalla de inicio...).

**Actualizar:** descarga el `Chronos.apk` nuevo e instálalo **encima** de la versión anterior, sin desinstalar:

```sh
adb install -r Chronos.apk
```

Se conservan tus ajustes, permisos, pantalla de inicio y la sesión de tu rastreador. Esto funciona porque todos los APK
llevan la misma firma ([`source/signing/`](source/signing)) y un número de versión que sube en cada publicación.

### Para quien mantiene el repositorio

1. En **Settings → Secrets and variables → Actions** crea el secreto `TMDB_KEY` (recomendado: sin él el APK se compila igual, pero sin ilustraciones ni logos).
   Opcionales: `NEXTDNS_PROFILE`, `NEXTDNS_API_KEY` y `WEATHER_CITY`.
2. Sube un cambio en `source/` a `main`, o ve a **Actions → Build Chronos APK → Run workflow**.
3. Aparece una nueva Release (`v1.0.N`) con `Chronos.apk`.

> Las claves van **solo** como secretos. Ojo: el APK compilado lleva dentro tu clave de TMDB, y las Releases de un
> repositorio público las puede descargar cualquiera. Usa una clave de TMDB gratuita solo para esto.
>
> La clave de firma es pública a propósito (sirve para que las actualizaciones se instalen encima, no para acreditar
> quién publicó el APK). Descarga Chronos solo de las Releases de este repositorio.

## Permisos y para qué sirven

Una TV no puede pedirlos con una ventana emergente, así que se conceden por ADB (la guía de instalación explica cada uno antes).

| Permiso | Para qué se usa | Lo que **no** hace |
|---|---|---|
| Pantalla de inicio + ayudante del botón Inicio (servicio de accesibilidad) | Hace que el botón Inicio del control abra Chronos | Solo ve la tecla Inicio y qué app está al frente. No puede leer la pantalla ni otras teclas |
| Acceso a notificaciones | Lee "reproduciendo ahora" (canción, artista, portada) de las apps de medios | Ignora el contenido de tus notificaciones |
| Audio (RECORD_AUDIO) | El visualizador lee el volumen de **salida** de la TV en vivo | No es el micrófono. No se graba, guarda ni envía nada |
| Ajustes seguros (WRITE_SECURE_SETTINGS) | Enciende y apaga el bloqueo por DNS privado; mantiene activo el ayudante de Inicio | Nada más |
| Datos de TV (READ_EPG_DATA) | Opcional: lee "Continuar viendo" de Netflix (Watch Next) | Solo lee las entradas de Netflix. Si tu TV no lo concede, simplemente no aparece nada de Netflix |
| Internet | Los servicios de abajo | - |

## Privacidad

- **Sin cuentas, analíticas, anuncios ni servidores de Chronos.** Chronos habla directamente con estos servicios por HTTPS:
  - **TMDB**: los títulos de lo que ves, para obtener ilustraciones.
  - **Trakt, Simkl, MDBList o WeTrakr** (solo el que conectes): lee tu progreso con tu propio inicio de sesión
    y, solo cuando lo pides, marca elementos como vistos o los quita de Continuar viendo (borra el
    progreso en pausa; en series, Trakt lo oculta del progreso, Simkl lo pasa a "En espera", MDBList lo marca
    como abandonado y WeTrakr lo pone en espera; todo se puede deshacer en el servicio). Chronos consulta la "última actividad" del servicio
    como máximo una vez por minuto y solo descarga la parte que cambió (más una actualización cada pocas horas para nuevas
    emisiones), como piden las guías de sincronización de los servicios.
  - **LRCLIB** y, solo si no tiene nada, **NetEase Cloud Music** y **lyrics.ovh**: la canción que suena (título, artista, duración), para obtener la letra.
  - **Open-Meteo**: tu ciudad elegida, para el clima.
  - **API de NextDNS**: tus estadísticas de rastreadores bloqueados, si lo configuraste.
  - **GitHub**: una vez al día, consulta la última versión publicada en Releases para mostrar "actualización disponible"
    (con un QR para descargarla). No se envía nada sobre ti. Los APK de Releases ya vienen con el aviso activado.
  - **Letras de canciones**: LRCLIB primero; si no tiene la canción, NetEase, KuGou, QQ Music y lyrics.ovh (solo se envían título,
    artista y duración).
- **Tu inicio de sesión del rastreador** se queda en la TV, en el almacenamiento privado de Chronos (excluido de las copias de seguridad de Android).
  Cambiar a otro rastreador cierra la sesión del anterior.
- **Proveedor de DNS**: en el panel de privacidad puedes alternar entre NextDNS (si hay perfil), AdGuard, Mullvad (bloqueo de
  anuncios), Control D o uno propio (`DNS_HOST`). Cloudflare y Quad9 no se ofrecen porque no bloquean anuncios.
- **Excepciones**: el DNS privado es de todo el sistema, así que no se puede excluir una app; con NextDNS (perfil + clave de API y
  registros activados) puedes permitir un dominio bloqueado desde "Excepciones".
- **Actualizar desde la propia app**: al abrir Chronos, si hay una versión nueva en Releases aparece una notificación arriba a la derecha; "Actualizar ahora" descarga el APK (con barra de progreso) y abre el instalador de Android. La primera vez la TV puede pedir permitir "Instalar apps desconocidas" para Chronos. Se instala encima y conserva tus ajustes.
- **Idioma**: en el menú de Chronos, "Idioma" alterna entre español e inglés (se recuerda). Los textos que no tengan traducción se ven en español.
- **Novedades**: con la clave de TMDB, una línea en Inicio muestra el próximo (o último) episodio de tus series.
- **El bloqueo por DNS está apagado hasta que lo enciendas.** Usa el DNS privado integrado de Android, así que cubre todas las
  apps de la TV, y se puede pausar o apagar en cualquier momento.

## Actualizar

Cuando haya un Chronos más nuevo, aparece un puntito en el botón "chronos" y el menú de Chronos dice **Actualización
disponible**. Pide a tu agente de IA que actualice Chronos: sigue la sección *Actualizar Chronos* de
[`AGENT_INSTALL.md`](AGENT_INSTALL.md) (descargar, recompilar en la misma computadora e instalar encima de la anterior). Tus
permisos, sesión y ajustes se conservan.

## Deshacer

La guía de instalación hace que el agente guarde los ajustes actuales de tu TV y escriba primero un **script para deshacer**. Al ejecutarlo
vuelven tu pantalla de inicio original, protector de pantalla, DNS y permisos. Después Chronos se puede
quitar con `adb uninstall dev.chronos.launcher`. No se elimina ni modifica nada del sistema de la TV.

## Compilar

```sh
cd source
cp keys.properties.example keys.properties   # luego completa tus claves
./gradlew assembleRelease                    # → app/build/outputs/apk/release/app-release.apk
```
Consulta [`AGENT_INSTALL.md`](AGENT_INSTALL.md) para instalar, permisos y notas de rendimiento.

## Créditos

- Hecho con [Claude Code](https://claude.com/claude-code). Kotlin + Jetpack Compose para TV.
- Ilustraciones y logos de [TMDB](https://www.themoviedb.org). *Este producto usa la API de TMDB pero no está
  respaldado ni certificado por TMDB.*
- Progreso de visionado de [Trakt](https://trakt.tv), [Simkl](https://simkl.com), [MDBList](https://mdblist.com) o [WeTrakr](https://wetrakr.com).
  *Chronos usa Trakt pero no está respaldado ni certificado por Trakt.* Los íconos de las apps de los cuatro servicios se muestran en
  la pantalla Conectar solo para identificarlos.
- Letras de [LRCLIB](https://lrclib.net), con NetEase Cloud Music y lyrics.ovh como respaldo; clima de [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
- Tipografía [Manrope](https://github.com/sharanda/manrope), bajo la licencia SIL Open Font License 1.1
  ([`licenses/OFL-Manrope.txt`](licenses/OFL-Manrope.txt)).
- NextDNS, Trakt, Simkl, MDBList, WeTrakr, TMDB, Spotify, Nuvio, Stremio y Netflix son marcas de sus respectivos dueños. Chronos no está afiliado a ninguno de ellos.

## Licencia

[GPL-3.0](LICENSE). Eres libre de usar, cambiar y compartir Chronos. Si compartes una versión modificada, debe
ser de código abierto bajo la misma licencia.
