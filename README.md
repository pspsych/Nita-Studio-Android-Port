# Nita Studio Android Port

Versión para Android de **Nita's Studio**, el editor de mods de Snake Engine (3DS).
Funciona desde **Android 7.0** en adelante, en teléfonos y tabletas de 64 y 32 bits.

- Tus mods están en la carpeta **`NitaStudio`** del almacenamiento del teléfono.
- FFmpeg va incluido dentro del APK: no hay que instalar nada más.

---

## Subirlo a GitHub y obtener el APK

### Con GitHub Desktop (lo más fácil)
1. Instala [GitHub Desktop](https://desktop.github.com) e inicia sesión.
2. Descomprime este proyecto en una carpeta.
3. **File → Add local repository…**, elige la carpeta y pulsa **create a repository**. Ponle de nombre `Nita-Studio-Android-Port`.
4. Pulsa **Publish repository**.

### Con la terminal
```bash
cd Nita-Studio-Android-Port
git init -b main
git add -A
git commit -m "Nita Studio Android Port"
git remote add origin https://github.com/TU_USUARIO/Nita-Studio-Android-Port.git
git push -u origin main
```

> Desde la página web también se puede, pero sólo acepta 100 archivos por vez: súbelo por partes y no olvides la carpeta `.github` (en muchos sistemas está oculta). Sin ella no se crea el APK.

### Descargar el APK
1. En tu repositorio abre la pestaña **Actions**. La tarea **Crear APK** empieza sola al subir el código.
2. Cuando salga la marca verde, entra en ella y descarga **NitaStudio-APK** (abajo, en *Artifacts*).

| Archivo | Para qué teléfono |
|---|---|
| `NitaStudio-Android-arm64-v8a.apk` | Casi todos los teléfonos actuales |
| `NitaStudio-Android-armeabi-v7a.apk` | Teléfonos viejos de 32 bits |
| `NitaStudio-Android-x86_64.apk` | Emuladores de PC |
| `NitaStudio-Android-universal.apk` | Todos (pesa más) |

Para publicar una versión en **Releases**, crea una etiqueta que empiece por `v`:
```bash
git tag v1.0 && git push origin v1.0
```

---

## Permiso de archivos

Cada vez que abres la app (o vuelves a ella) comprueba el permiso. Si falta, lo pide. Si dices que no, la app **no se cierra**: trabaja en una carpeta privada, muestra un aviso y lo vuelve a pedir la próxima vez. Al dar el permiso, lo que hayas hecho en la carpeta privada pasa solo a `NitaStudio`.

- Android 7 a 10: ventana normal de permisos.
- Android 11 o más: pantalla "Acceso a todos los archivos".

## Controles táctiles

| Gesto | Qué hace |
|---|---|
| Tocar | Elegir / pulsar |
| Mantener pulsado | Menú (como el clic derecho) |
| Arrastrar un número de lado a lado | Cambiar su valor |
| Tocar dos veces un número | Escribirlo |
| Dos dedos en el lienzo | Mover y acercar |
| Flechas en pantalla (`x1` / `x10`) | Mover de 1 en 1 o de 10 en 10 |
| `[ ]` | Lienzo a pantalla completa |
| `Obj` / `Off` / `Pos` / `Mov` | Qué se mueve al arrastrar |
| Botón Atrás | Cierra lo de encima; al final vuelve a la lista de mods |

También funcionan ratón y teclado físico, con los atajos del programa original.
Si todo se ve muy grande o muy pequeño: **IDE Settings → HUD Scale**.

## Qué cambia respecto a la versión de Windows

- *Windows Tools* (códecs, miniaturas y registro de Windows) no existe en Android; en su lugar está **Android Tools**.
- *Run with Citra / Azahar* copia el mod a la carpeta del emulador y lo abre. Android no permite arrancar el juego directamente.
- En pantallas pequeñas el explorador de archivos ocupa toda la zona de trabajo en vez de ir abajo.
- No está el desenfoque de ventanas, y en los juegos base no se vuelven a empaquetar los atlas de semanas y álbumes: las imágenes se guardan sueltas.
- Modo 3D, "Eye" y Tween Slop están rehechos y no son idénticos al original.

---

## Tu propia firma (opcional)

El proyecto trae una clave de firma pública para que el APK se pueda instalar y actualizar. Cualquiera que vea el repositorio puede usarla. Si vas a repartir la app, crea la tuya:

```bash
keytool -genkeypair -keystore mia.keystore -alias mia -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 mia.keystore
```
Y en **Settings → Secrets and variables → Actions** añade `KEYSTORE_BASE64` (el texto anterior), `KEYSTORE_PASSWORD`, `KEY_ALIAS` y `KEY_PASSWORD`. No subas `mia.keystore` al repositorio.

## Compilarlo en tu PC

Abre la carpeta con Android Studio. Usa JDK 17, SDK 34, NDK `27.2.12479018`, CMake `3.22.1` y Gradle 8.7.

```
app/src/main/java/     ventana de Android, permisos, teclado
app/src/main/cpp/core  formatos (T3X, RawTex, ADP, SNAKY), dibujo, sonido
app/src/main/cpp/ui    pantallas del editor
app/src/main/assets/   recursos de Nita's Studio
app/ffmpeg/            FFmpeg ya compilado para cada tipo de teléfono
tools/                 cómo se compiló FFmpeg
```

## Licencias

El port se distribuye bajo **GPL v3** (archivo `LICENSE`), porque incluye FFmpeg con x264 y código de tex3ds. Los recursos e imágenes de Nita's Studio son de su autor.

| Componente | Licencia |
|---|---|
| [FFmpeg 7.1.1](https://ffmpeg.org) (con x264, LAME, Vorbis, Opus, libvpx 1.15.0, libwebp, zlib) | GPL v3 |
| [tex3ds](https://github.com/devkitPro/tex3ds) (compresión T3X/ETC1) | GPL v3 |
| [Dear ImGui 1.93.1](https://github.com/ocornut/imgui) | MIT |
| [miniaudio](https://miniaud.io), [stb_image](https://github.com/nothings/stb) | Dominio público / MIT |
| [nlohmann/json 3.11.3](https://github.com/nlohmann/json) | MIT |
| rg_etc1 | zlib |
| Fuentes DejaVu Sans y Open Sans | Libres (Bitstream Vera / OFL o Apache 2.0) |
