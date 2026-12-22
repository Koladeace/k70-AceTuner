# K70 Ace Tuner

Modulo combinado **KernelSU + LSPosed** para el **Redmi K70 (`vermeer`)** en Android 17 / HyperOS 4.0.
Objetivo: mejorar bateria y estabilidad de WiFi/datos sin romper telefono, sin forzar 5 GHz y sin tocar las SIMs.

Version actual: **app / modulo LSPosed v1.2.0 (versionCode 12)** y **modulo KernelSU v1.1.0 (versionCode 110)**.

## Componentes

### 1. App / modulo LSPosed (`com.k70ace.tuner`)

Interfaz renovada con tema claro/oscuro (sigue el modo del sistema), cabecera con estado en vivo (bateria en anillo, monitor, permiso, perfil KernelSU y red) y 4 pestanas:

- **Panel**: resumen con bateria, temperatura, CPU, RAM, red y pantalla; **graficos en tiempo real** de los ultimos 10 min (muestreo cada 2 s) de bateria %, temperatura, CPU %, RAM % y red (descarga/subida); tarjeta de **salud de bateria** (salud estimada, ciclos, capacidad, historial de 24 h y **auditor de consumo** bajo demanda); tarjeta de wakelocks con interruptor general y ultimos recortes; tarjeta **KernelSU real** (`k70ctl status`: perfil, modo frio, refresco, qdisc, sysctl, ajustes globales, salud de bateria) con botones `balanced`, `battery`, **Modo frio (60 Hz)**, **Auto-frio**, `Restaurar` y `Actualizar`; acciones rapidas (**Aplicar ahora**, **Conceder permiso con Root**).
- **Registro**: log persistente en tiempo real con filtros (Todos, Wakelock, KSU, Red, Sistema, Bateria, App), auto-scroll, copiar, compartir y limpiar.
- **Ajustes**: interruptores de wakelocks, presets rapidos (30/60/120 s), duracion maxima 15..300 s, **Solo pantalla apagada**, **Excluir procesos auxiliares** (por defecto), etiquetas protegidas editables (Conservador/Estricto/personalizado), **configuracion por app** (maximo propio o eximir), **monitor en tiempo real** (ahorro y modo noche), **modo frio automatico**, **alcance LSPosed** (anadir/quitar apps), resumen del aprendizaje local, **diagnostico y reparacion de red**, **copias de seguridad JSON** (exportar/importar) y **ajustes originales**; diagnostico (permiso, modulo, LSPosed, monitor, ultimos recortes) y accesos a bateria sin restricciones / Autostart de HyperOS.
- **Updates**: actualizador via GitHub Releases con verificacion **SHA-256** (campo `digest` de la API), **firma y version** antes de instalar, cancelar descarga, limpiar cache y auto-check al abrir la app (limitado en frecuencia). Instalacion con **Root (KernelSU)** o **instalador normal**.

Comportamiento del modulo LSPosed:
- Limita los `PARTIAL_WAKE_LOCK` de las apps incluidas en el alcance de LSPosed (por defecto Facebook, Messenger, Instagram y TikTok; se pueden anadir mas desde LSPosed o con reglas por app en la app).
- Convierte `acquire()` en `acquire(maximo)` y recorta timeouts mayores que el maximo configurado; tambien limita `acquire(0)` / timeouts sin limite.
- Respeta wakelocks criticos (llamadas, VoIP, audio, telefono, GPS, WiFi, Bluetooth, camara, etc.) y procesos auxiliares si la opcion esta activa.
- La configuracion se comparte entre la app y las apps enganchadas mediante `Settings.Global` (`k70_tuner_*`), porque en Android 17 las apps en alcance no pueden consultar el `ContentProvider` del modulo. Un `ContentObserver` invalida la cache al instante al cambiar un ajuste.
- **Aplicar ahora** fuerza el cierre de las apps del alcance (y las de reglas por app) para que lean la configuracion nueva al arrancar; HyperOS las reabrira cuando las uses.
- **Quick Settings Tile** ("K70 Limite") para activar/desactivar el limite de wakelocks desde la barra de ajustes rapidos; tiles adicionales **"K70 Frio"** (modo frio manual) y **"K70 Perfil"** (alterna `balanced`/`battery`).
- **Alcance LSPosed desde la app**: la pestana *Ajustes* permite consultar, anadir y quitar paquetes del alcance de `com.k70ace.tuner` usando Root y un helper SQLite (`assets/lsp_scope.dex`). La DB de LSPosed se respalda en `/data/local/tmp/k70_lsp_scope_backup.db`; el cambio se aplica tras **reiniciar** y nunca se reinicia `lspd` a mano.

### 2. Modulo KernelSU (`k70_tuner`)
- Aplica `fq_codel` en `wlan0`, `rmnet_data0` y `rmnet_data1`.
- Sysctl: `tcp_fastopen=3`, `tcp_slow_start_after_idle=0`, `tcp_mtu_probing=1`, `tcp_tw_reuse=2`, congestion `cubic` sinon.
- Ajustes globales del perfil `balanced`: escaneo WiFi siempre apagado, throttling activado, log verbose apagado, datos moviles siempre activos apagado y recomendaciones de red apagadas (`network_recommendations_enabled=-1`; HyperOS ignora el valor `0`).
- No cambia AOD, refresco de 120 Hz, DNS privado ni SIMs con el perfil `balanced` por defecto.
- Perfil `battery` manual: apaga AOD y limita el refresco a 60 Hz.
- **Modo frio opcional** (desactivado por defecto, independiente de `balanced`): limita el refresco a 60 Hz sin tocar AOD ni cambiar el perfil; al desactivarlo restaura el refresco original (120 Hz / automatico). Se activa desde el Panel o con `k70ctl cold on|off`.
- **Modo frio automatico** (desactivado por defecto, archivo `cold_auto` separado de `cold_mode`): solo actua con bateria <30 % sin cargador, temperatura >=42 C o de noche con pantalla apagada; permanece activo hasta <39.5 C / >33 % con histeresis de 90 s. **Se apaga al cargar y siempre que haya un juego en primer plano**, incluso con temperatura alta. La deteccion de juegos usa `UsageStatsManager` (permiso `PACKAGE_USAGE_STATS` concedido una vez por Root con `appops`) y, si no hay acceso de uso, un respaldo Root ligero cada ~20 s. Se controla con `k70ctl cold auto on|off` o desde la app.
- **Salud de bateria e historial**: `k70ctl status` incluye salud, ciclos, capacidad estimada y estado; la app guarda `files/battery_history.csv` (cada 30 min, max. 200 lineas) y calcula un resumen cacheado.
- **Diagnostico/reparacion de red**: `k70ctl netdiag` y `k70ctl netrepair` (desde la app o consola) revisan y reinician de forma segura el estado de red sin tocar SIMs ni forzar 5 GHz.
- **Ajustes originales**: `k70ctl orig` muestra el respaldo de ajustes y sysctl originales; `k70ctl restore` restaura ajustes, perfil `balanced` y limpia `cold_mode`/`cold_auto`.
- Respaldos en `/data/adb/k70-tuner/` (`orig.settings`, `orig.sysctl`); se restauran con `k70ctl restore` o al desinstalar el modulo.
- Canal de actualizacion KernelSU mediante `updateJson` en `module.prop` (`update.json` en este repositorio).

## Monitor en tiempo real y HyperOS

HyperOS mata procesos de apps en segundo plano con frecuencia. Para que el monitor y el registro en tiempo real sobrevivan:

- **Servicio en primer plano** (`MonitorService`) con notificacion persistente y `START_STICKY`; el sistema lo reinicia si lo mata.
- **Arranque automatico** (`BootReceiver` para `BOOT_COMPLETED` y `MY_PACKAGE_REPLACED`).
- **Registro persistente** en archivo rotativo (`monitor.log`): al reiniciarse el proceso recarga el historial y anota el aviso de reinicio.
- **Heartbeat** cada 60 s (cada 5 min con ahorro y pantalla apagada; cada 10 min en modo noche) y deteccion de cierres/reinicios (log "Monitor reiniciado tras cierre del proceso").
- **Ahorro con pantalla apagada** (activado por defecto): muestreo cada 15 s, Root cada 60 s y estado KernelSU cada 5 min; al encender la pantalla vuelve a 2 s/8 s/30 s. Con **modo noche** activo y pantalla apagada en la franja nocturna (23:00-07:00 por defecto, personalizable o aprendida localmente): muestreo cada 30 s, Root cada 2 min y KernelSU cada 10 min. Se puede desactivar en *Ajustes > Monitor en tiempo real* si necesitas el maximo detalle en segundo plano. Reduce consumo y calor.
- **Aprendizaje local** (`LearningEngine`): agrega muestras por hora en `files/learning.json` (guardado cada ~5 min y al cerrar) para estimar la franja nocturna solo con datos suficientes; nunca ejecuta auditorias pesadas en segundo plano.
- **Salud, alertas y notificaciones**: recordatorios de bateria baja, temperatura alta y carga lenta con histeresis; **auditor de consumo** (`dumpsys batterystats`) solo bajo demanda desde el Panel.
- Recomendado en HyperOS: en *Ajustes > Aplicaciones > K70 Ace Tuner* activa **Autostart** y **Ahorro de bateria: sin restricciones** (hay botones directos en la pestana Ajustes). Acepta tambien el permiso de **notificaciones**. Al activar el modo frio automatico por primera vez, acepta/o concede con Root el acceso de uso para detectar juegos en primer plano.
- El monitor muestrea bateria/temperatura/CPU/RAM/red/pantalla cada ~2 s y consulta Root cada ~8 s con pantalla encendida para leer `/proc/stat` (CPU), `logcat` de LSPosed, `tuner.log` y `module.prop`; `k70ctl status` se consulta cada ~30 s. En Android 17 SELinux bloquea `/proc/stat` y `/proc/loadavg` para apps normales, por eso la CPU se calcula con Root.
- **Copias de seguridad**: desde *Ajustes* se exporta/importa un JSON (via selector de archivos SAF) con la configuracion global, los ajustes locales del monitor/modo noche y hasta 300 lineas recientes del registro.

## Instalacion

1. Instala el zip del modulo KernelSU desde KernelSU Manager (o `ksud module install`).
2. Instala el APK de la app `K70Tuner-v1.2.0.apk`.
3. Abre la app y pulsa **Conceder permiso con Root** (o ejecuta):
   ```sh
   su -c "pm grant com.k70ace.tuner android.permission.WRITE_SECURE_SETTINGS"
   ```
   Si vas a usar el modo frio automatico, la app concede ademas el acceso de uso con Root; tambien puedes hacerlo manualmente:
   ```sh
   su -c "appops set com.k70ace.tuner GET_USAGE_STATS allow"
   ```
4. Acepta el permiso de notificaciones y activa Autostart / bateria sin restricciones en HyperOS.
5. Activa el modulo en LSPosed y marca las apps de su alcance (o gestiona el alcance desde *Ajustes > Alcance LSPosed*; si lo cambias desde la app, reinicia el sistema para aplicarlo). Fuerza el cierre de esas apps, usa **Aplicar ahora** o reinicia.

## Uso

- **Panel**: consulta graficos, salud de bateria e historial; ejecuta el auditor de consumo bajo demanda; aplica perfiles KernelSU, modo frio/auto-frio o reinicia las apps del alcance con **Aplicar ahora**.
- **Registro**: revisa lo que hace el sistema en tiempo real (wakelocks recortados por LSPosed, eventos KernelSU, red, pantalla, bateria, juegos en primer plano, cierres de HyperOS). Filtra por Wakelock, KSU, Red, Sistema, Bateria o App.
- **Ajustes**: activa/desactiva el limite, elige preset de duracion, activa "Solo pantalla apagada" o "Excluir procesos auxiliares", edita etiquetas protegidas y reglas por app, activa modo noche y auto-frio, gestiona el alcance de LSPosed, revisa el aprendizaje local y el diagnostico (copiable), ejecuta diagnostico/reparacion de red y exporta/importa copias JSON u originales.
- Estado del modulo KernelSU por consola:
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl status"
  ```
- Perfil bateria (manual):
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl battery"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl balanced"
  ```
- Modo frio (60 Hz sin tocar AOD):
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl cold on"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl cold off"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl cold auto on"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl cold auto off"
  ```
- Diagnostico/reparacion de red y ajustes originales:
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl netdiag"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl netrepair"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl orig"
  ```
- Restaurar ajustes originales (deja `balanced`, desactiva modo frio manual y auto):
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl restore"
  ```

## Canal de actualizaciones

- **App**: pestana *Updates* -> *Buscar actualizacion* (o auto-check al abrir). Consulta `https://api.github.com/repos/Koladeace/k70-AceTuner/releases/latest`, descarga el primer asset `.apk`, verifica SHA-256 (`digest`), firma y `versionCode` mayor, y luego instala con Root o con el instalador normal.
- **Modulo KernelSU**: KernelSU Manager lee `updateJson` de `module.prop` (`https://raw.githubusercontent.com/Koladeace/k70-AceTuner/main/update.json`) y consulta `update.json`.
- El repositorio `Koladeace/k70-AceTuner` debe ser publico: el telefono consulta GitHub sin sesion. Si la busqueda responde `404`, comprueba que el repositorio y su Release sean visibles sin iniciar sesion (`https://api.github.com/repos/Koladeace/k70-AceTuner/releases/latest`).
- Tras actualizar con Root se intenta volver a conceder `WRITE_SECURE_SETTINGS` y sincronizar la configuracion. Si se instalo con el instalador normal y el permiso se pierde, concede de nuevo el permiso.
- Si reinstalas la app desde cero, vuelve a conceder el permiso.

## Publicar una nueva version

Requisitos: Android SDK build-tools 36.0.0, platform android-36, JDK 21, Python, `gh` autenticado y el keystore de depuracion (`~/.android/debug.keystore`, pass `android`). Los APKs deben firmarse siempre con la misma clave para que el actualizador pueda instalar encima.

1. App: cambia `android:versionCode` y `android:versionName` en `lsposed-app/AndroidManifest.xml`.
2. Modulo KernelSU: cambia `version` y `versionCode` en `ksu-module/module.prop`, y actualiza `update.json`.
3. Compila:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\build-apk.ps1
   powershell -ExecutionPolicy Bypass -File .\build-ksu.ps1
   ```
4. Actualiza `README.md` y `CHANGELOG.md`, haz commit/push y publica el release con el tag de la version de la app:
   ```powershell
   gh release create v1.2.0 --repo Koladeace/k70-AceTuner --title "K70 Ace Tuner v1.2.0" --notes-file CHANGELOG.md `
     "build\K70Tuner-v1.2.0.apk" "build\K70-Ace-Tuner-v1.1.0.zip"
   ```
   El actualizador de la app toma el primer asset `.apk` del release mas reciente y GitHub calcula su `digest` SHA-256 automaticamente. En `update.json` el `digest` del zip es informativo para el modulo KernelSU.

## Revertir

- KernelSU: desinstala el modulo desde KernelSU Manager (ejecuta `uninstall.sh` y restaura los ajustes) o usa `k70ctl restore`.
- LSPosed: desactiva el modulo, quita apps de su alcance o desinstala la app. Si editaste el alcance desde la app, la DB tiene respaldo en `/data/local/tmp/k70_lsp_scope_backup.db`.
- Monitor: desactivalo en *Ajustes > Monitor en tiempo real* o desinstala la app; el log esta en `files/monitor.log`, el aprendizaje en `files/learning.json` y el historial de bateria en `files/battery_history.csv` (se borran con la app).
- Modo frio automatico: desactivalo en *Ajustes* o con `k70ctl cold auto off`.
