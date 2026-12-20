# K70 Ace Tuner - Changelog

## Modulo KernelSU 1.0.2 (versionCode 102)
- Canal de actualizacion movido al repositorio publico `Koladeace/k70-AceTuner` (`updateJson` en `module.prop`).
- Sin cambios funcionales: mismo perfil `balanced`, `fq_codel`, sysctl y `network_recommendations_enabled=-1`.

## App / modulo LSPosed 1.0.6 (versionCode 7)
- Actualizador integrado apuntando al repositorio publico `Koladeace/k70-AceTuner`.
- Mensaje claro si el repositorio o su Release no estan disponibles publicamente (HTTP 404).
- Sin cambios funcionales: limite de wakelocks parciales, configuracion por `Settings.Global`, alcance Facebook/Messenger/Instagram/TikTok.

## Modulo KernelSU 1.0.1 (versionCode 101)
- Canal de actualizacion integrado para KernelSU Manager (`updateJson` en `module.prop`).
- Perfil `balanced`: `network_recommendations_enabled=-1` (HyperOS ignora el valor `0` y mantiene `1`; con `-1` si queda desactivado).
- Sin cambios en AOD, refresco (120 Hz), DNS privado ni SIMs.

## App / modulo LSPosed 1.0.5 (versionCode 6)
- Nuevo canal de actualizacion integrado via GitHub Releases: buscar actualizacion, ver novedades y descargar el APK.
- Instalacion normal con `ApkProvider` (sin AndroidX) o instalacion directa con Root (KernelSU).
- Al actualizar con Root se vuelve a conceder `WRITE_SECURE_SETTINGS`.
- Resto de funciones sin cambios: limite de wakelocks parciales, configuracion por `Settings.Global`, alcance Facebook/Messenger/Instagram/TikTok.

## App / modulo LSPosed 1.0.4 (versionCode 5)
- Configuracion compartida mediante `Settings.Global` (`k70_tuner_*`) por restricciones de visibilidad de Android 17.
- La app escribe con `WRITE_SECURE_SETTINGS` y migra las claves faltantes al arrancar.

## Modulo KernelSU 1.0.0 (versionCode 100)
- Version inicial: `fq_codel`, TCP tuning, escaneo WiFi, datos moviles siempre activos y recomendaciones de red.
- Perfil `balanced` por defecto y perfil `battery` manual (AOD off + 60 Hz).
