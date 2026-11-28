# Clave de firma de Chronos

`chronos.keystore` es la clave con la que se firman **todos** los APK de Chronos (los de GitHub Actions y los
que compilas en tu computadora). Al usar siempre la misma firma, cada versión nueva se instala **encima** de la
anterior sin desinstalar, y conserva tus ajustes, permisos y sesión del rastreador.

Es pública a propósito (la contraseña está en `app/build.gradle.kts`), igual que la clave de depuración de Android.
Sirve para dar continuidad a las actualizaciones, **no** para probar quién publicó el APK. Descarga Chronos solo de
las Releases de este repositorio.

**No la cambies ni la borres**: con otra clave, Android rechaza instalar encima de una versión anterior
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) y hay que desinstalar primero.
