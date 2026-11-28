# Mi Música

Reproductor para Android que lee la música guardada en tu teléfono. Incluye listas de reproducción, búsqueda, favoritos, modo aleatorio, repetir, historial y organización por artista y álbum.

## Requisitos (en tu PC)

- Node.js 22 o más reciente
- Android Studio actualizado (trae el SDK de Android y Java 21)

## Compilar el APK

1. Descomprime la carpeta y abre una terminal dentro de `mimusica-app`.
2. Instala las dependencias:
   ```
   npm install
   npx cap sync android
   ```
3. Abre el proyecto en Android Studio:
   ```
   npx cap open android
   ```
4. Espera a que termine "Gradle sync".
5. Menú **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
6. Android Studio te avisa cuando termina. El archivo queda en:
   `android/app/build/outputs/apk/debug/app-debug.apk`

## Instalar en el teléfono

- **Opción A:** conecta el teléfono por USB con la *Depuración USB* activada y dale ▶ (Run) en Android Studio.
- **Opción B:** pasa `app-debug.apk` al teléfono, ábrelo y acepta "Instalar apps de origen desconocido".

La primera vez la app pide permiso para acceder a música y audio: acéptalo.

## Cambiar la interfaz

Toda la interfaz está en `www/index.html`. Después de editarla ejecuta `npx cap sync android` y vuelve a compilar.

## Estructura

- `www/index.html`: interfaz (HTML, CSS y JS).
- `android/app/src/main/java/com/nahun/mimusica/MusicPlugin.java`: plugin nativo que lee la biblioteca (MediaStore), las portadas y reproduce el audio.
- `android/app/src/main/java/com/nahun/mimusica/MainActivity.java`: registra el plugin.
- `android/app/src/main/AndroidManifest.xml`: permisos de audio.
