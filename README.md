# minion-dock

Soporte de escritorio AMOLED para un POCO X4 Pro 5G (MIUI 14, 6,67", horizontal) conectado por USB-C a un PC Windows. El teléfono muestra un salvapantallas Minion con reloj, fecha en español y el tiempo de Palma de Mallorca; un toque abre la app oficial de Grok Bot y, tras inactividad, vuelve solo al salvapantallas.

## Piezas

| Carpeta | Qué es |
| --- | --- |
| [`preview/`](preview/) | Simulador web interactivo 20:9, fondo `#000000`. GitHub Pages lo publica desde `main`. |
| [`android/`](android/) | App Kotlin (minSdk 29, targetSdk 34). El workflow `build-apk` genera `minion-dock-debug.apk`. |
| [`windows/`](windows/) | Companion PowerShell: `/ping` en el puerto 18492, `adb reverse` y arranque oculto. |
| [`setup-poco/`](setup-poco/) | Pasos y script para el 3 de enero, después de Mi Unlock + Magisk. |

## Probar ya, sin desbloquear el móvil

```bash
cd preview
python3 -m http.server 4173
```

Abre `http://127.0.0.1:4173` en el PC o en el POCO. La barra de simulación permite:

- interruptor **PC encendido / PC apagado**
- **Botón de encendido manual**
- toque para ver la lista simulada de Grok Bot
- **Volver a Minion** y timeout de inactividad (10 s por defecto en el simulador)
- pantalla completa horizontal

En el teléfono bloqueado, el APK puede instalarse si ya hay depuración USB. Sin root, al “apagar” el PC la app atenúa a negro en lugar de dormir el panel.

## Tiempo

Open-Meteo, sin API key:

`https://api.open-meteo.com/v1/forecast?latitude=39.5696&longitude=2.6502&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=Europe/Madrid`

La app Android cachea la respuesta en SharedPreferences y refresca cada 30 minutos. Si no hay red, se muestra un fallback limpio.

## Sincronización con el PC

El teléfono consulta `http://127.0.0.1:18492/ping` (vía `adb reverse`) o la IP LAN configurada. El companion Windows responde `{ "ok": true, "awake": true, "state": "awake" }` mientras el PC está despierto.

## Compilar Android

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

El APK queda en `android/app/build/outputs/apk/debug/app-debug.apk`.

## Día 3

Sigue [`setup-poco/README.md`](setup-poco/README.md).
