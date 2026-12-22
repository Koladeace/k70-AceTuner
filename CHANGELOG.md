# K70 Ace Tuner - Changelog

## App / modulo LSPosed 1.2.0 (versionCode 12) + Modulo KernelSU 1.1.0 (versionCode 110)
- **Salud de bateria**: `k70ctl status` anade seccion de bateria (salud, ciclos, capacidad, temperatura, corriente, tension, limite de carga informativo) y la app muestra tarjeta con salud estimada, ciclos e historial de 24 h (`files/battery_history.csv`, max. 200 lineas, cada 30 min).
- **Auditor de consumo bajo demanda**: boton en el Panel que ejecuta `dumpsys batterystats --checkin` con Root y resume el consumo estimado por app; nunca se ejecuta en segundo plano.
- **Modo frio automatico**: desactivado por defecto y separado del modo manual (`cold_auto` / `cold_mode`). Actua con bateria <30 % sin cargador, temperatura >=42 C o de noche con pantalla apagada; histeresis (39.5 C / 33 %, 90 s). **Se apaga al cargar y con un juego en primer plano** (deteccion con `UsageStatsManager` usando `PACKAGE_USAGE_STATS` concedido por Root, con respaldo Root ligero cada ~20 s si no hay acceso de uso). Boton en Panel/Ajustes y `k70ctl cold auto on|off`.
- **Modo noche del monitor**: con ahorro y pantalla apagada en la franja nocturna (23:00-07:00 por defecto, personalizable) baja a 30 s, Root 2 min, KernelSU ~10 min y latido ~10 min.
- **Aprendizaje local** (`files/learning.json`): agrega muestras por hora y ajusta la franja nocturna solo con datos suficientes; guardado cada ~5 min y al cerrar.
- **Diagnostico de red**: `k70ctl netdiag` y `netrepair` (tambien en Ajustes) revisan y reparan de forma segura el estado de red sin tocar SIMs ni forzar 5 GHz.
- **Alcance LSPosed desde la app**: consultar/anadir/quitar paquetes del alcance de `com.k70ace.tuner` via Root y helper SQLite (`assets/lsp_scope.dex`), con respaldo de la DB en `/data/local/tmp/k70_lsp_scope_backup.db`. Aviso claro de que el cambio se aplica tras **reiniciar**; no se relanza `lspd`.
- **Copias de seguridad JSON** (exportar/importar via SAF): configuracion global, ajustes locales del monitor/modo noche y hasta 300 lineas de registro.
- **Ajustes originales**: `k70ctl orig` muestra el respaldo original y `k70ctl restore` restaura ajustes, perfil `balanced` y limpia `cold_mode`/`cold_auto`.
- **Nuevos tiles**: "K70 Frio" (modo frio manual) y "K70 Perfil" (alterna `balanced`/`battery`), ademas de "K70 Limite".
- **Diagnostico y registro** ampliados con bateria, auto-frio, modo noche, historial y eventos de juego en primer plano (solo con auto-frio activo, sin ruido).
- **Compilacion**: `build-apk.ps1` empaqueta las clases en `classes.jar` antes de `d8` para evitar limites de longitud de linea.

## App / modulo LSPosed 1.1.3 (versionCode 11) + Modulo KernelSU 1.0.3 (versionCode 103)
- **Modo frio opcional (60 Hz)**: boton en el Panel para limitar el refresco a 60 Hz sin tocar AOD ni cambiar el perfil `balanced`. Desactivado por defecto y reversible: al apagarlo restaura `peak_refresh_rate`/`min_refresh_rate` originales. Desactivalo para jugar si quieres 120 Hz.
- **Perfil battery corregido**: al cambiar de `battery` a `balanced` ahora restaura AOD y refresco en el acto (antes hacia falta un segundo toque o quedaba el estado mezclado).
- **Restaurar** deja el perfil en `balanced` y desactiva el modo frio, ademas de restaurar los ajustes originales.
- El Panel KernelSU muestra el estado del modo frio y los valores actuales de refresco/AOD.

## App / modulo LSPosed 1.1.2 (versionCode 10)
- **Ahorro con pantalla apagada**: el monitor baja de 2 s a 15 s, las consultas Root de 6-8 s a 60 s y el estado KernelSU de 20-30 s a 5 min cuando la pantalla esta apagada. Al encenderla vuelve al modo en tiempo real.
- **Menos consumo y calor**: menos despertares del CPU y menos procesos `su`/`logcat` en segundo plano; se mantiene el registro persistente y el servicio en primer plano.
- **Interruptor** en *Ajustes > Monitor en tiempo real* para desactivar el ahorro si se necesita el maximo detalle con la pantalla apagada.
- La pantalla encendida/apagada se detecta al instante para cambiar de ritmo sin esperas.

## App / modulo LSPosed 1.1.1 (versionCode 9)
- **CPU real en Android 17**: SELinux bloquea `/proc/stat` y `/proc/loadavg` para apps normales; el monitor ahora los lee con Root y calcula el uso de CPU, manteniendo los graficos y el latido.
- **Menos errores de Root**: se evitan lineas marcadoras (`@@...@@`) como texto de error y se muestra el motivo real cuando Root no responde.
- **Notificaciones**: boton "Permiso notificaciones" en Ajustes para abrir los ajustes de notificacion de la app si se denegaron.

## App / modulo LSPosed 1.1.0 (versionCode 8)
- **Interfaz renovada** con tema claro/oscuro, cabecera con estado en vivo (bateria en anillo, monitor, permiso, perfil KernelSU y red) y 4 pestanas: Panel, Registro, Ajustes y Updates.
- **Graficos en tiempo real** (ultimos 10 min, muestreo cada 2 s): bateria %, temperatura, CPU %, RAM % y red (descarga/subida).
- **Monitor en tiempo real** (`MonitorService`): servicio en primer plano con notificacion persistente, `START_STICKY`, arranque automatico (`BootReceiver`) y registro persistente rotativo (`monitor.log`) para sobrevivir a cierres de HyperOS. Botones para bateria sin restricciones y Autostart.
- **Registro en tiempo real** con filtros (Todos/Wakelock/KSU/Red/Sistema), auto-scroll, copiar, compartir y limpiar.
- **Panel KernelSU real**: perfil actual, qdisc wlan0, sysctl y ajustes globales via `k70ctl status`; botones `balanced`, `battery`, restaurar y actualizar estado.
- **Aplicacion inmediata**: `ContentObserver` sobre `Settings.Global` invalida la cache al instante; boton **Aplicar ahora** que reinicia las apps del alcance (y las de reglas por app).
- **Presets rapidos** de duracion (30/60/120 s), opcion **Solo pantalla apagada**, **Excluir procesos auxiliares** (`:fbns`, `:pretosproc`, etc. por defecto) y limite de wakelocks tambien para `acquire(0)`/timeout sin limite.
- **Configuracion por app** (`app_overrides` JSON): maximo de segundos propio o eximir la app.
- **Etiquetas protegidas editables** (modo Conservador/Estricto/personalizado) ademas de las palabras criticas por defecto.
- **Diagnostico en app**: estado real de `WRITE_SECURE_SETTINGS`, notificaciones, optimizacion de bateria, modulo, apps con hooks, ultimos recortes y boton para conceder el permiso con Root.
- **Actualizador reforzado**: verificacion SHA-256 del asset (`digest` de GitHub), firma y version con `PackageManager`, cancelar descarga, limpieza de cache, auto-check al abrir (con limite de frecuencia) y comprobacion al volver a la app (`onResume`).
- **Quick Settings Tile** para activar/desactivar el limite de wakelocks desde la barra de ajustes rapidos.
- Reaplicacion de configuracion y estado al volver a la app (`onResume`).
- Modulo KernelSU sin cambios funcionales (v1.0.2 / 102).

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
