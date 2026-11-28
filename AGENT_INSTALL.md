# Instalar Chronos: instrucciones para el agente de IA

[English](AGENT_INSTALL.en.md)

Estás ayudando a una persona a instalar **Chronos**, una pantalla de inicio personalizada para Android TV, a partir del código en `source/`.
Lee todo este archivo antes de empezar. `README.md` es el resumen para la persona: remítela ahí para saber qué hace
Chronos y por qué necesita cada permiso.

Trabaja por **fases** y termina cada una antes de empezar la siguiente. Explica en lenguaje sencillo lo que vas a hacer.
**Pregunta antes de cada cambio en la TV.**

---

## 0. Reglas (vienen de incidentes reales; síguelas al pie de la letra)

1. **Nunca elimines, deshabilites ni "limpies" paquetes del sistema**, incluido el launcher propio de la TV. Quitar módulos
   centrales de Android (adservices, sdksandbox, ondevicepersonalization, healthconnect...) dejó una TV en bucle de arranque durante el
   desarrollo de Chronos y obligó a restablecerla de fábrica. Chronos va *al lado* del launcher original. Nunca
   lo reemplaza.
2. **Todo cambio en la TV debe ser reversible.** Haz una copia de seguridad primero (fase 2) y mantén al día el script para deshacer.
3. **Pregunta antes de cada cambio en la TV** (instalar, conceder permisos, ajustes). Di qué hace y cómo se deshace.
4. **No pulses botones de la TV** (`adb shell input keyevent ...`) mientras la persona la usa. Pídele que
   use el control remoto, o pide permiso para tomar el control en una prueba medida.
5. **Nunca ejecutes `am force-stop dev.chronos.launcher`.** Android desactiva entonces su servicio de accesibilidad del botón
   Inicio. Para reiniciar Chronos, pulsa Inicio en el control remoto o reinstala.
6. **Las claves son de la persona.** Pídele *sus propias* claves. Nunca inventes, reutilices ni busques las de
   otra persona. Nunca las muestres completas, no las subas a git ni las pongas en otro lugar que no sea `source/keys.properties`.
7. Después de escribir ajustes o desinstalar algo, **espera ~30 s antes de reiniciar** (Android guarda el estado de
   paquetes y ajustes con retraso), y vuelve a comprobar cuando arranque.
8. Edita los archivos fuente con herramientas compatibles con UTF-8. En Windows, no pases los archivos por
   `Get-Content`/`Set-Content` de PowerShell 5.1 (corrompe caracteres como · ° … —).

---

## 1. Revisar la TV y la computadora

**TV.** La persona activa las opciones de desarrollador (Ajustes → Preferencias del dispositivo → Acerca de → pulsar *Compilación* 7 veces),
y luego **Depuración USB** / **Depuración de red** (el nombre varía según la marca). Conecta con
`adb connect <IP-de-la-TV>[:5555]`. En TVs más nuevas usa *Depuración inalámbrica* → `adb pair` y luego `adb connect`.
Acepta el aviso en la TV.

Recoge y muestra a la persona:
```sh
adb shell getprop ro.build.version.release      # versión de Android: debe ser 9 o superior
adb shell getprop ro.build.version.sdk          # nivel de API: debe ser 28 o más
adb shell getprop ro.product.model
adb shell getprop ro.product.manufacturer
adb shell cat /proc/meminfo | head -1           # RAM
adb shell wm size                               # resolución (la interfaz está pensada para 1920x1080)
adb shell dumpsys SurfaceFlinger | grep -i "GLES"   # GPU + versión de OpenGL ES (el visualizador necesita ES 3.0)
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell pm list packages | grep -i -E "nuvio|stremio|netflix|spotify"
```
Detente y avisa a la persona si la TV tiene una versión anterior a Android 9. Si OpenGL ES es menor que 3.0, Chronos sigue
funcionando; solo que el visualizador no está disponible y el modo música usa la pantalla de portada del álbum.

**Computadora.** Necesita:
- **JDK 17** (por ejemplo Eclipse Temurin 17).
- Herramientas de línea de comandos del **SDK de Android** con `platforms;android-34`, `build-tools;34.0.0` y `platform-tools`
  (adb). No hace falta Android Studio. Escribe la ubicación del SDK en `source/local.properties` como
  `sdk.dir=/ruta/al/sdk`; en Windows, escápala así: `sdk.dir=C\:\\ruta\\al\\sdk`.
- **Gradle** ya viene incluido: usa `source/gradlew` (o `gradlew.bat` en Windows). Descarga Gradle 8.7 por sí mismo.

> **Alternativa sin JDK ni SDK:** cada versión se publica como `Chronos.apk` en **Releases** del repositorio (ver "Descargar el APK" en
> `README.md`). Si la persona lo descarga de ahí, salta la compilación de la fase 4 y ve directo a `adb install`.
> Necesitarás solo `adb` en la computadora.

---

## 2. Copia de seguridad de los ajustes actuales de la TV (antes de *cualquier* cambio)

Guarda la salida en `veil-backup.txt` junto a este archivo:
```sh
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell cmd role get-role-holders --user 0 android.app.role.HOME      # Android 10+
adb shell settings get secure screensaver_components
adb shell settings get secure screensaver_enabled
adb shell settings get secure enabled_accessibility_services
adb shell settings get secure accessibility_enabled
adb shell settings get secure enabled_notification_listeners
adb shell settings get global private_dns_mode
adb shell settings get global private_dns_specifier
adb shell pm list packages -s > veil-system-packages.txt                # solo referencia; nunca actúes sobre él
```
Luego **escribe un script para deshacer** los cambios en esta TV, para el sistema operativo de la persona (`undo-veil.sh` o `undo-veil.ps1`), a partir de
esos valores. Debe:
- **Inicio:** devolver el rol de inicio al launcher original. En Android 10+:
  `cmd role add-role-holder --user 0 android.app.role.HOME <paquete original>`. En Android 9:
  `cmd package set-home-activity --user 0 <componente original>`.
- **Protector de pantalla:** restaurar `screensaver_components` al valor guardado.
- **Accesibilidad:** quitar *solo* `dev.chronos.launcher/dev.veil.launcher.HomeButtonService` de
  `enabled_accessibility_services`, conservando cualquier otro servicio. Poner `accessibility_enabled` en 0 solo si
  no queda nada más.
- **Notificaciones:** `cmd notification disallow_listener dev.chronos.launcher/dev.veil.launcher.MediaListener`
- **DNS:** restaurar `private_dns_mode` y `private_dns_specifier` a los valores guardados. Si un valor era `null`,
  usar `settings delete global <nombre>`.
- **Final:** esperar 30 s y luego mostrar el titular del rol de inicio para que la persona vea que funcionó.
- Mencionar al final: `adb uninstall dev.chronos.launcher` quita Chronos por completo.

Muéstrale el script a la persona antes de continuar.

---

## 3. Las claves de la persona

Copia `source/keys.properties.example` a `source/keys.properties` y complétalo **con la persona**.
Guíala para conseguir cada clave:

- **TMDB_KEY** (obligatoria, para las ilustraciones): cuenta de themoviedb.org → Settings → API → solicitar una clave
  (Developer, uso personal). Usa la **"API Key" v3**, no el token largo de acceso de lectura.
- **Trakt, Simkl, MDBList o WeTrakr** (para *Continuar viendo*): **no hay nada que configurar.** Deja vacías las líneas `TRAKT_*`,
  `SIMKL_CLIENT_ID`, `MDBLIST_CLIENT_ID` y `WETRAKR_CLIENT_ID` y la compilación usa las apps compartidas de Chronos
  (`source/trakt.properties`, `simkl.properties`, `mdblist.properties`, `wetrakr.properties`; públicas a propósito, las apps de inicio de sesión en TV
  no tienen secreto). Pregunta qué rastreador usa. Iniciarán sesión después **en la TV**: "Conectar un rastreador" en Inicio
  les deja elegir Trakt, Simkl, MDBList o WeTrakr y muestra un código QR y un código corto para su teléfono. Su cuenta
  nunca entra en el código. Solo hay un rastreador conectado a la vez.
  Continuar viendo abre los elementos en **Nuvio**, **Stremio** o **Netflix** (se elige una vez en el menú de Chronos, *Reproducir series
  con*). El reproductor debe sincronizar su progreso con la misma cuenta de rastreador (Nuvio sincroniza con Trakt; revisa los
  ajustes del reproductor para Simkl, MDBList o WeTrakr).
  - **Netflix** no envía su progreso a ningún rastreador. Por eso Chronos lee además la lista "Watch Next" de Android TV (ver el permiso
    `READ_EPG_DATA` en la fase 4). Es opcional y depende de que la TV lo permita.
  - Solo si quieren **su propia app de Trakt**: trakt.tv → Settings → Your API Apps → New application, cualquier
    nombre, URI de redirección `urn:ietf:wg:oauth:2.0:oob`. Pueden ingresar su ID de cliente en la TV (Conectar Trakt →
    *Usar tu propia app de Trakt*). Chronos lo guarda en la TV y también lo escribe en
    `/sdcard/Android/data/dev.chronos.launcher/files/trakt.properties`. Al recompilar, cópialo a
    `keys.properties` para que quede integrado: `adb shell cat /sdcard/Android/data/dev.chronos.launcher/files/trakt.properties`.
    Deja `TRAKT_CLIENT_SECRET` vacío: las apps nuevas de Trakt son solo PKCE.
- **NextDNS** (opcional): **pregunta a la persona si quiere usar NextDNS** para el interruptor de bloqueo de anuncios.
  Explica primero la opción: con NextDNS (cuenta gratuita en nextdns.io, con sus propias listas de bloqueo) Chronos también muestra
  cuántos rastreadores se bloquearon hoy y esta semana. Sin él, el interruptor usa AdGuard DNS (sin cuenta,
  sin contador). Ambos bloquean en todo el sistema solo cuando se enciende el interruptor.
  - Si **sí**: completa `NEXTDNS_PROFILE` (el ID de la página de configuración de my.nextdns.io, p. ej. `abc123`) y
    `NEXTDNS_API_KEY` (al final de la página de la cuenta). Luego indícale que configure **Settings → Logs → Retention**
    en NextDNS a **1 semana o más**. Con una retención menor NextDNS borra los días anteriores, así que "esta
    semana" siempre será igual a "hoy". El cambio solo conserva datos desde ese momento, así que el conteo semanal se va llenando
    en los días siguientes.
  - Si **no**: deja ambos vacíos.
- **WEATHER_CITY** (opcional): el nombre de una ciudad. También se puede definir después en la TV, en el menú de Chronos.
- **UPDATE_CHECK**: **pregunta a la persona** si Chronos puede buscar actualizaciones. Está **apagado por defecto**. Si lo activa
  (`UPDATE_CHECK=true`), una vez al día Chronos pregunta a la API pública de GitHub la fecha del último cambio de código y, si es más
  reciente que su versión, muestra un puntito en el botón "chronos" y una fila "Actualización disponible" en el menú de Chronos (nunca una
  ventana emergente). No se envía nada sobre la persona; GitHub solo ve una dirección IP.

Cambiar las claves implica recompilar (van incluidas en la app). Nunca subas ni compartas `keys.properties`;
ya está en la lista de `source/.gitignore`.

---

## 4. Compilar e instalar

```sh
cd source
./gradlew assembleRelease          # Windows: gradlew.bat assembleRelease
```
Instala solo después de `BUILD SUCCESSFUL`. En Windows, R8 a veces bloquea `classes.dex`; basta con volver a ejecutar
la compilación. La app queda en `source/app/build/outputs/apk/release/app-release.apk`. Está firmada con la clave del proyecto
(`source/signing/chronos.keystore`), la misma que usan las Releases de GitHub. Por eso un APK compilado en cualquier computadora, o
descargado de Releases, se instala **encima** de cualquier otro de Chronos sin desinstalar. Nunca cambies ni borres esa clave.
Para que un APK nuevo reemplace a uno ya instalado, su `versionCode` debe ser igual o mayor; las Releases suben el número solas.

Pregunta y luego ejecuta:
```sh
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant dev.chronos.launcher android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant dev.chronos.launcher android.permission.RECORD_AUDIO
adb shell pm grant dev.chronos.launcher com.android.providers.tv.permission.READ_EPG_DATA   # opcional: Continuar viendo de Netflix; puede ser rechazado por esta TV, no pasa nada
adb shell cmd notification allow_listener dev.chronos.launcher/dev.veil.launcher.MediaListener
```
Ayudante del botón Inicio: **añade** al final de la lista existente, separado por ':', sin reemplazarla:
```sh
adb shell settings get secure enabled_accessibility_services     # p. ej. "null" o "a/b:c/d"
adb shell settings put secure enabled_accessibility_services "<existente>:dev.chronos.launcher/dev.veil.launcher.HomeButtonService"
adb shell settings put secure accessibility_enabled 1
```
(Si el valor existente es `null` o está vacío, pon solo la entrada de Chronos.) Chronos también lo reactiva por sí mismo si
Android lo desactiva alguna vez.

Haz que Chronos sea la pantalla de inicio:
```sh
adb shell cmd role add-role-holder --user 0 android.app.role.HOME dev.chronos.launcher        # Android 10+
adb shell cmd package set-home-activity --user 0 dev.chronos.launcher/dev.veil.launcher.MainActivity   # Android 9 (o como alternativa)
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME   # comprobar
```
Chronos Ambient como protector de pantalla (el tiempo de espera propio de la TV no se toca):
```sh
adb shell settings put secure screensaver_components dev.chronos.launcher/dev.veil.launcher.VeilDream
```
Las instalaciones nuevas necesitan todos los permisos anteriores. Las actualizaciones (`install -r`) los conservan.

**Sobre el botón Inicio:** en Google TV, Inicio va primero al launcher de Google y Chronos lo reemplaza (un parpadeo breve). Es
lo esperado y aceptado. En otras TVs, Inicio suele abrir Chronos directamente. No deshabilites el
launcher original para "arreglar" el parpadeo (regla 1).

---

## 5. Primer uso y comprobaciones (la persona usa el control remoto)

Guíala y confirma que cada cosa funciona:
1. **Inicio** muestra Chronos. Pulsa Inicio dentro de otra app: vuelve a Chronos.
2. **Conectar un rastreador**: elige Trakt, Simkl, MDBList o WeTrakr, escanea el código QR (o ingresa el código en el
   sitio del servicio) y Continuar viendo se llena. Luego, en el menú de Chronos, *Reproducir series con*: Nuvio,
   Stremio o Netflix, y pulsa una serie para comprobar que abre el episodio correcto.
3. **Ilustraciones y logos** cargan. Si faltan, la clave de TMDB es incorrecta.
4. **Fila de apps**: Chronos empieza con TizenTube, Nuvio y Spotify fijados. Las que no estén instaladas
   simplemente se omiten (la fila siempre termina con *Todas las apps*). Ayúdales a fijar sus propias apps: *Todas las apps* → mantén
   OK sobre una app → *Fijar en Inicio*. Las apps fijadas se pueden mover a izquierda/derecha del mismo modo.
5. **Menú de Chronos** (OK en el botón "chronos" de arriba a la izquierda): qué app reproduce las series, tema, ciudad del clima, modo
   música (portada o visualizador), ajustes del visualizador.
6. **Botón de privacidad**: al encenderlo se activa el DNS cifrado. Navega un poco para comprobar que los sitios siguen cargando. Pausar/apagar funcionan.
7. **Música**: reproduce algo en Spotify o similar y abre Ambient (menú de Chronos → *Iniciar Chronos Ambient*, o espera
   al protector de pantalla). La portada, o el visualizador, debe reaccionar. Si la canción tiene letra, aparece sincronizada.
8. **Netflix (opcional)**: empieza un título en Netflix, vuelve a Inicio y comprueba si aparece en Continuar viendo. Si no aparece,
   la TV no concedió `READ_EPG_DATA`; no es un fallo de Chronos.

Registros útiles: `adb logcat -s VeilViz VeilAudio VeilSync AndroidRuntime`
- `VeilViz` registra los fps del visualizador cada 10 s.
- `VeilAudio` registra estadísticas del seguimiento del ritmo cada 5 s (bpm, cuántos golpes cayeron en el tiempo).
- `VeilSync` registra qué se pidió a los rastreadores y por qué (nunca los datos).
- `AndroidRuntime` muestra los cierres inesperados.

---

## 6. Rendimiento en esta TV (probablemente es más lenta que la TV en la que se creó Chronos)

Chronos se afinó en un Google TV Streamer (GPU PowerVR GE9215). La mayoría de las TVs son parecidas o más lentas. **Mide;
no adivines.** Pide permiso primero si vas a pulsar botones del control remoto tú mismo.

```sh
adb shell dumpsys gfxinfo dev.chronos.launcher reset
# ...la persona usa Inicio unos 20 s: se mueve entre tarjetas, abre el menú de Chronos y el panel de privacidad...
adb shell dumpsys gfxinfo dev.chronos.launcher | grep -E "Total frames|Janky frames|90th|95th"
```
- Se espera que Inicio en reposo dibuje solo ~30 fps (el lento desplazamiento del fondo) con casi nada de saltos.
- Al moverse entre tarjetas, alrededor de un 5 % de fotogramas con saltos es normal.
- Visualizador: `VeilViz` debería reportar ~30 fps.

### Modo ligero (solo para ti, el agente; úsalo únicamente si hace falta)

Hay un interruptor de compilación para TVs lentas. **Está apagado por defecto. Mantenlo apagado salvo que las mediciones muestren que la TV
no da abasto**, por ejemplo Inicio o la navegación entre tarjetas con más de ~15 % de fotogramas con saltos de forma constante, o el visualizador
muy por debajo de 25 fps. En ese caso, explica el compromiso a la persona y pregunta antes de activarlo. Cambia:
- el visualizador se dibuja a 640x360 en vez de 960x540, con un búfer interno más pequeño (más suave, aproximadamente la mitad del trabajo);
- se apaga el lento paneo/zoom del fondo de Inicio (la ilustración queda quieta).

Para activarlo, añade `LITE_MODE=true` a `source/keys.properties`, recompila, `adb install -r` y mide
de nuevo para confirmar que ayudó. Para apagarlo, quita la línea (o pon `false`) y recompila. No lo menciones en
`README.md`.

Antes del modo ligero, o en lugar de él, la persona puede bajar **Estelas** y **Resplandor** en los ajustes del visualizador.

---

## 7. Actualizar Chronos

Cuando la persona pida actualizar Chronos (sirve cualquier computadora: la clave de firma va incluida en el
repositorio, y también puedes instalar directamente el `Chronos.apk` de la última Release):

1. **Obtén el código nuevo:** `git pull` en este repositorio. Si cambiaron archivos por su cuenta, muéstrales lo que
   `git pull` sobrescribiría y pregunta primero. Si descargaron un ZIP en vez de clonar, descarga el nuevo
   ZIP y copia dentro sus `source/keys.properties` y `source/local.properties`.
2. **Lee qué cambió** (`git log --oneline` desde su versión) y cuéntaselo en una o dos frases.
   Si `keys.properties.example` ganó líneas nuevas, pregunta por esas claves (las antiguas se quedan como están).
3. **Compila:** `./gradlew assembleRelease` con su `keys.properties` actual (Windows: vuelve a ejecutar si
   `classes.dex` está bloqueado).
4. **Encuentra la TV:** el puerto de depuración inalámbrica cambia tras un reinicio, así que reconecta con
   `adb mdns services` / `adb connect <ip:puerto>` si hace falta.
5. **Pregunta y luego instala:** `adb install -r app/build/outputs/apk/release/app-release.apk`.
   Una actualización lo conserva todo: permisos, pantalla de inicio, protector de pantalla, sesión del rastreador y ajustes. No hay
   que repetir ningún permiso. Nunca desinstales para "arreglar" una actualización; si falla con `INSTALL_FAILED_UPDATE_INCOMPATIBLE`,
   mira Solución de problemas y pregunta antes de desinstalar (eso restablece todo).
6. **Comprueba:** Inicio sigue abriendo Chronos y el puntito del botón "chronos" desapareció.

Las reglas de la sección 0 siguen vigentes: no pulses botones de la TV mientras la usan, ni force-stop.

---

## 8. Si cambias el código

Reglas que mantienen Chronos fluido en GPUs de TV débiles:
- **Pre-renderiza todo lo que sea de pantalla completa.** Los degradados a pantalla completa en vivo, el desenfoque con `RenderEffect` y los
  modos de mezcla no estándar (Overlay/Screen) cuestan 15–35 ms por fotograma cada uno en GPUs de TV. Todo lo que se anima en Inicio se apoya en
  imágenes pre-renderizadas (ver `HomeShade`, `FrostCache`, `SlideshowShade`).
- **Lee los valores de animación en `graphicsLayer {}` / bloques de dibujo**, no durante la composición, o toda la pantalla
  se recompone en cada fotograma.
- **Mantén `clearAndSetSemantics {}` en las raíces de la app, el protector y los diálogos.** El ayudante de Inicio de Chronos es un
  servicio de accesibilidad, así que Compose cree que puede haber un lector de pantalla activo y reconstruiría su árbol de semántica en
  cada fotograma animado (~70 % del hilo principal).
- **Desvanece con `CompositingStrategy.ModulateAlpha`**, no con capas fuera de pantalla.
- **Perfila:** Chronos es `profileable`.
  `adb shell simpleperf record --app dev.chronos.launcher --duration 8 -g -o /data/local/tmp/p.data`, luego
  `simpleperf report --sort symbol --children`. Decodifica los nombres con `app/build/outputs/mapping/release/mapping.txt`.
- La interfaz está diseñada para 1920x1080 con densidad 2 (basada en dp). Otras resoluciones se escalan.
- Pruebas unitarias: `./gradlew testReleaseUnitTest`.
- Los textos de la interfaz están en español, directamente en los archivos de `ui/` (no en `strings.xml`). Mantén ese idioma al añadir pantallas.
- Cuidado al traducir o renombrar: algunos textos entre comillas son **valores de código** (p. ej. `"blocked"` en `NextDnsStats.kt`,
  o `"veil"` / `"viz"` como claves de ajustes). No los cambies.

## Solución de problemas

- **`INSTALL_FAILED_UPDATE_INCOMPATIBLE`**: el APK instalado tiene otra firma (por ejemplo, uno compilado antes de que existiera
  `source/signing/`). Pregunta, luego `adb uninstall dev.chronos.launcher` e instala de nuevo. Habrá que repetir todos los permisos. Solo ocurre una vez.
- **`INSTALL_FAILED_VERSION_DOWNGRADE`**: el APK es más viejo que el instalado. Instala el de la Release más reciente.
- **El botón Inicio deja de abrir Chronos**: comprueba que `enabled_accessibility_services` siga conteniendo la entrada de Chronos y que
  `accessibility_enabled` sea 1 (regla 5: no force-stop).
- **No aparece "reproduciendo ahora"**: repite `cmd notification allow_listener ...`.
- **Visualizador ausente o plano**: vuelve a conceder `RECORD_AUDIO`. Si el menú dice "no compatible con esta TV", la
  GPU no tiene OpenGL ES 3.0.
- **No aparece Netflix en Continuar viendo**: la TV no concedió `READ_EPG_DATA` o no tiene proveedor "Watch Next". Prueba el comando `pm grant`
  de la fase 4; si lo rechaza, no hay forma de leerlo y se puede seguir usando Netflix como reproductor.
- **El puerto ADB de la TV cambia tras un reinicio** (depuración inalámbrica): reconecta con `adb mdns services` /
  `adb connect`.
