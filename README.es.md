# Fingerprint's

[English](README.md) | [Русский](README.ru.md) | [Español](README.es.md)

Motor de superposición y animaciones de desbloqueo por huella dactilar para Android construido con AccessibilityService y un renderizador View personalizado (LiquidDropView).

## Cómo funciona

En lugar de modificar el firmware del sistema o depender de hooks privados de la pantalla de bloqueo, la aplicación combina un AccessibilityService de Android (TouchDetectorOverlayService) con una View de superposición personalizada (LiquidDropView):

1. **Seguimiento de pantalla y estado:** Supervisa el encendido/apagado de pantalla (ACTION_SCREEN_ON, ACTION_SCREEN_OFF), el desbloqueo del keyguard (ACTION_USER_PRESENT y KeyguardManager.isKeyguardLocked()) y los eventos de accesibilidad para saber si el dispositivo está bloqueado, desbloqueándose o ya en la pantalla de inicio.
2. **Flujo de toque y desbloqueo del lector:** Observa los toques en la pantalla de bloqueo y los eventos del lector usando la configuración del sensor (SCANNER_OPTICAL y SCANNER_ULTRASONIC), coordenadas (pos_x, pos_y) y tamaños. El modo óptico se activa al tocar la pantalla de bloqueo y transiciona suavemente al desbloquear sin repetir una ráfaga duplicada; el modo ultrasónico gestiona las ráfagas de toque/desbloqueo con tiempos propios.
3. **Filtrado de métodos distintos a la huella:** Rastrea el uso de la cámara y eventos de interfaz de credenciales/rostro en la pantalla de bloqueo (PIN, contraseña, patrón, bouncer, indicadores faciales) para que los desbloqueos que no son por huella no disparen animaciones de huella.
4. **Renderizado de superposición y limpieza:** Dibuja ondas, gotas, ráfagas/estelas de emojis, iconos, símbolos o GIF dentro de una ventana de accesibilidad sin interceptación de toques (TYPE_ACCESSIBILITY_OVERLAY) sincronizada con fondos de pantalla y colores del tema, y limpia la vista al terminar la animación o al bloquear/desbloquear.

## Características

* **Soporte para lectores ópticos y ultrasónicos:** Gestión independiente de tiempos y transiciones según el tipo de sensor de huella.
* **Supresión de desbloqueos sin huella:** Evita animaciones durante el desbloqueo facial, introducción de PIN / contraseña / patrón y uso activo de la cámara.
* **Personalización visual y de movimiento:** Coordenadas configurables del lector (pos_x, pos_y), tamaño de icono y de efecto, velocidad de animación (anim_speed_pct), modos de animación (ráfagas/estelas de emojis y modo pantalla completa), símbolos personalizados y GIF/iconos propios (custom_fp_icon.gif).
* **Adaptación a fondo de pantalla y tema:** Utiliza fondos en caché o del sistema (wallpaper_source.png / has_custom_wallpaper) y actualiza dinámicamente los colores del tema.

## Estructura del proyecto

- app/build/outputs/apk/debug/app-debug.apk - APK de depuración compilado
- app/src/main/AndroidManifest.xml - Declaraciones de servicio, receptores y permisos
- app/src/main/java/com/custom/glassfp/TouchDetectorOverlayService.java - Máquina de estados, lógica de toque/desbloqueo, filtros y ciclo de vida de la superposición
- app/src/main/java/com/custom/glassfp/LiquidDropView.java - Renderizador de vista, animaciones, iconos, transiciones y dibujo de fondo/tema
- app/src/main/res/ - Diseños, recursos gráficos, cadenas y temas
- gradlew.bat - Wrapper de Gradle para compilaciones locales
- README.md - Documentación principal del proyecto

## Instalación

### Opción 1: Instalar el archivo APK directamente

1. Descarga el archivo APK desde la sección Releases en GitHub (o usa app\build\outputs\apk\debug\app-debug.apk).
2. Abre el archivo APK en tu dispositivo Android y permite instalar desde orígenes desconocidos si el sistema lo solicita.
3. Abre Ajustes -> Accesibilidad y activa o reinicia Fingerprint's.

### Opción 2: Instalar mediante ADB

adb install -r app\build\outputs\apk\debug\app-debug.apk

Después de instalar por ADB, activa o reinicia Fingerprint's en Ajustes -> Accesibilidad.

## Compilar desde el código fuente

.\gradlew.bat assembleDebug

El APK compilado se genera en app\build\outputs\apk\debug\app-debug.apk.

## Problemas conocidos

* **Activación con cualquier toque en la pantalla de bloqueo:** Actualmente tocar cualquier zona de la pantalla de bloqueo dispara la animación.

## Notas de la versión (v0.1.0)

Primera versión (v0.1.0) con animaciones de desbloqueo óptico y ultrasónico, filtrado de rostro/PIN/contraseña/cámara y opciones de personalización visual.