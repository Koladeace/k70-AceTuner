# K70 Ace Tuner

Modulo combinado **KernelSU + LSPosed** para el **Redmi K70 (`vermeer`)** en Android 17 / HyperOS 4.0.
Objetivo: mejorar bateria y estabilidad de WiFi/datos sin romper telefono, sin forzar 5 GHz y sin tocar las SIMs.

## Componentes

### 1. App / modulo LSPosed (`com.k70ace.tuner`)
- Limita los `PARTIAL_WAKE_LOCK` de las apps incluidas en el alcance de LSPosed (`Facebook`, `Messenger`, `Instagram`, `TikTok` por defecto; se pueden anadir mas).
- Convierte `acquire()` en `acquire(maximo)` y recorta timeouts mayores que el maximo configurado (15..300 s, por defecto 60 s).
- Respeta wakelocks criticos (llamadas, VoIP, audio, telefono, GPS, WiFi, Bluetooth, camara, etc.).
- La configuracion se comparte entre la app y las apps enganchadas mediante `Settings.Global` (`k70_tuner_*`), porque en Android 17 las apps en alcance no pueden consultar el `ContentProvider` del modulo.
- **Actualizador integrado via GitHub Releases** (`Koladeace/k70-AceTuner`): boton *Buscar actualizacion*, novedades del release e instalacion con el **instalador normal** o directamente con **Root (KernelSU)**.

### 2. Modulo KernelSU (`k70_tuner`)
- Aplica `fq_codel` en `wlan0`, `rmnet_data0` y `rmnet_data1`.
- Sysctl: `tcp_fastopen=3`, `tcp_slow_start_after_idle=0`, `tcp_mtu_probing=1`, `tcp_tw_reuse=2`, congestion `cubic` sinon.
- Ajustes globales del perfil `balanced`: escaneo WiFi siempre apagado, throttling activado, log verbose apagado, datos moviles siempre activos apagado y recomendaciones de red apagadas (`network_recommendations_enabled=-1`; HyperOS ignora el valor `0`).
- No cambia AOD, refresco de 120 Hz, DNS privado ni SIMs.
- Perfil `battery` manual: apaga AOD y limita el refresco a 60 Hz.
- Respaldos en `/data/adb/k70-tuner/` (`orig.settings`, `orig.sysctl`); se restauran con `k70ctl restore` o al desinstalar el modulo.
- **Canal de actualizacion KernelSU** mediante `updateJson` en `module.prop` (`update.json` en este repositorio).

## Instalacion

1. Instala el zip del modulo KernelSU desde KernelSU Manager (o `ksud module install`).
2. Instala el APK de la app.
3. Concede el permiso necesario para escribir la configuracion:
   ```sh
   su -c "pm grant com.k70ace.tuner android.permission.WRITE_SECURE_SETTINGS"
   ```
4. Activa el modulo en LSPosed y marca las apps de su alcance. Fuerza el cierre de esas apps o reinicia.

## Uso

- Abre **K70 Ace Tuner** para cambiar el limite de wakelocks y los interruptores. Los ajustes se aplican en hasta 60 s o al forzar el cierre de la app.
- Estado del modulo KernelSU:
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl status"
  ```
- Perfil bateria (manual):
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl battery"
  su -c "sh /data/adb/modules/k70_tuner/k70ctl balanced"
  ```
- Restaurar ajustes originales:
  ```sh
  su -c "sh /data/adb/modules/k70_tuner/k70ctl restore"
  ```

## Canal de actualizaciones

- **App**: *K70 Ace Tuner > Actualizaciones > Buscar actualizacion*. Consulta `https://api.github.com/repos/Koladeace/k70-AceTuner/releases/latest` y descarga el primer asset `.apk`.
- **Modulo KernelSU**: KernelSU Manager lee `updateJson` de `module.prop` (`https://raw.githubusercontent.com/Koladeace/k70-AceTuner/main/update.json`) y consulta `update.json`.
- El repositorio `Koladeace/k70-AceTuner` debe ser publico: el telefono consulta GitHub sin sesion. Si la busqueda responde `404`, comprueba que el repositorio y su Release sean visibles sin iniciar sesion (`https://api.github.com/repos/Koladeace/k70-AceTuner/releases/latest`).
- Tras actualizar con Root se intenta volver a conceder `WRITE_SECURE_SETTINGS`. Si se instalo con el instalador normal y el permiso se pierde, ejecuta de nuevo el `pm grant`.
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
4. Actualiza `CHANGELOG.md`, haz commit/push y publica el release con el tag de la version de la app:
   ```powershell
   gh release create v1.0.6 --repo Koladeace/k70-AceTuner --title "K70 Ace Tuner v1.0.6" --notes-file CHANGELOG.md `
     "build\K70Tuner-v1.0.6.apk" "build\K70-Ace-Tuner-v1.0.2.zip"
   ```
   El actualizador de la app toma el primer asset `.apk` del release mas reciente.

## Revertir

- KernelSU: desinstala el modulo desde KernelSU Manager (ejecuta `uninstall.sh` y restaura los ajustes) o usa `k70ctl restore`.
- LSPosed: desactiva el modulo, quita apps de su alcance o desinstala la app.
- El desinstalador del modulo tambien elimina `/data/adb/k70-tuner`.
