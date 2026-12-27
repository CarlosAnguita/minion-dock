# Configuración del POCO X4 Pro 5G · domingo 3 de enero

Esta guía asume que el bootloader se desbloquea ese día con Mi Unlock y que Magisk queda instalado. Hasta entonces puedes probar el diseño y la máquina de estados con la vista previa web y, si ya hay depuración USB, con el APK en modo sin root (pantalla negra atenuada cuando el PC se apaga).

## Antes del día 3

1. En el PC Windows, instala [platform-tools](https://developer.android.com/tools/releases/platform-tools) y deja `adb` en el PATH.
2. Arranca el companion:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\windows\minion-dock-pc.ps1
   ```
3. Opcional: `.\windows\install-autostart.ps1` para que `/ping` viva en segundo plano al iniciar sesión.
4. Abre `preview/index.html` o GitHub Pages y prueba horizontal 20:9: PC on/off, botón manual, toque a Grok Bot y vuelta por inactividad.
5. Descarga `minion-dock-debug.apk` del artifact de GitHub Actions cuando el workflow `build-apk` termine.

## Día 3 · orden exacto

1. Copia de seguridad. Mi Unlock borra el teléfono.
2. Desbloquea el bootloader con Mi Unlock (hace falta la espera de Xiaomi si aún no ha vencido).
3. Instala Magisk parcheando el `boot.img` de MIUI 14 del POCO X4 Pro 5G (`veux`).
4. Activa Opciones de desarrollador y Depuración USB. Acepta la huella RSA del PC.
5. Instala el módulo Magisk de **Advanced Charging Controller (ACC)**.
6. En PowerShell, desde la raíz del repo:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\setup-poco\setup-poco.ps1 -ApkPath .\minion-dock-debug.apk
   ```
7. El script:
   - instala el APK
   - concede notificaciones, overlay, accesibilidad y `adb reverse tcp:18492 tcp:18492`
   - ejecuta `acc 80 75` y `prioritizeBattIdleMode=true` si ACC ya está en el PATH de root
   - desactiva la lista segura de bloatware MIUI 14
8. Abre Minion Dock. Pulsación larga en la esquina superior izquierda:
   - elige **Grok Bot** (`ai.x.grok.bot`) en el selector de apps
   - activa **Usar root** cuando Magisk ya conceda `su`
   - deja el timeout de inactividad en 60 s o el valor que prefieras
9. Concede root a Minion Dock la primera vez que Magisk lo pida, para `KEYCODE_WAKEUP` / `KEYCODE_SLEEP`.
10. Comprueba: PC encendido despierta el dock; PC apagado apaga la pantalla; con el PC apagado, el botón físico de encendido mantiene la pantalla hasta volver a pulsarlo.

## Carga al 80 %

En una shell root del teléfono:

```sh
acc 80 75
acc -s prioritizeBattIdleMode=true
acc
```

`prioritizeBattIdleMode` hace que, con el cargador puesto, el teléfono intente alimentarse del dock y no ciclar la batería.

## Bloatware MIUI 14 (desactivar, no borrar)

Lista usada por el script, reversible con `adb shell pm enable <paquete>`:

- `com.miui.analytics`
- `com.miui.msa.global`
- `com.xiaomi.mipicks`
- `com.xiaomi.glgm`
- `com.miui.bugreport`
- `com.miui.yellowpage`
- `com.miui.hybrid`
- `com.miui.hybrid.accessory`
- `com.miui.videoplayer`
- `com.miui.player`
- `com.xiaomi.midrop`
- `com.facebook.services`
- `com.facebook.system`
- `com.facebook.appmanager`
- `com.netflix.partner.activation`
- `com.google.android.apps.tachyon`
- `com.miui.android.fashiongallery`
- `com.miui.cleanmaster`
- `com.xiaomi.joyose`

No se tocan teléfono, ajustes, System UI, Play Store ni la app de Grok Bot.

## Companion Windows

- `windows/minion-dock-pc.ps1`: HTTP local `/ping` en `18492`, `adb reverse` automático, estado `awake` / `suspending`.
- `windows/install-autostart.ps1` y `windows/uninstall-autostart.ps1`.

Si el cable USB no hace reverse, en ajustes del dock puedes poner la IP LAN del PC. El firewall de Windows debe permitir el puerto 18492 en red privada.
