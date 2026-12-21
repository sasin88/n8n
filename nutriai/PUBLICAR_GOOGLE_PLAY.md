# Publicar NutriAI en Google Play

La app se firma con una **clave de subida** que creas tú. La clave **nunca** va al repositorio:
vive en tu ordenador (con copia de seguridad) y en los secretos de GitHub.

Google Play usa "Firma de apps de Google Play": Google guarda la clave final de la app y tú
solo usas la clave de subida. Si algún día la pierdes, se puede pedir a Google que la cambie
desde Play Console, pero es lento: guárdala bien.

## 1. Crear la clave (una sola vez)

Necesitas Java 17 (viene con Android Studio). En una terminal, **fuera de la carpeta del repo**:

```bash
keytool -genkeypair -v -keystore nutriai-upload.jks -alias nutriai-upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

Te pedirá una contraseña y tus datos (nombre, país…). Usa la misma contraseña para el
keystore y la clave si te la pide dos veces.

Guarda **ya** en tu gestor de contraseñas:
- el archivo `nutriai-upload.jks` (adjunto o en un sitio seguro, con una segunda copia),
- la contraseña,
- el alias: `nutriai-upload`.

## 2. Guardar la clave en GitHub (secretos)

En GitHub: repo `sasin88/n8n` → **Settings → Secrets and variables → Actions → New repository secret**.
Crea estos cuatro:

| Secreto | Valor |
|---|---|
| `NUTRIAI_KEYSTORE_BASE64` | el archivo `.jks` en base64 (ver abajo) |
| `NUTRIAI_KEYSTORE_PASSWORD` | la contraseña del keystore |
| `NUTRIAI_KEY_ALIAS` | `nutriai-upload` |
| `NUTRIAI_KEY_PASSWORD` | la contraseña de la clave (normalmente la misma) |

Para sacar el base64 y copiarlo al portapapeles:
- **Mac:** `base64 -i nutriai-upload.jks | pbcopy`
- **Windows (PowerShell):** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("nutriai-upload.jks")) | Set-Clipboard`
- **Linux:** `base64 -w0 nutriai-upload.jks`

## 3. Generar el paquete para Google Play

GitHub → **Actions → "NutriAI Google Play (AAB)" → Run workflow**. Indica:
- `version_code`: 1 la primera vez; después siempre un número mayor que el anterior.
- `version_name`: el texto visible, por ejemplo `1.0.0`.

Al terminar, descarga el artefacto `nutriai-play-aab-<n>` (contiene `app-release.aab`).

## 4. Subirlo a Play Console

1. Crea la app en [Play Console](https://play.google.com/console) (cuenta de desarrollador de pago único).
2. En **Pruebas → Prueba interna**, crea una versión y sube `app-release.aab`. Acepta la
   "Firma de apps de Google Play" cuando lo pida.
3. Completa la ficha, la política de privacidad y el cuestionario de seguridad de datos antes de
   pasar a producción.

Importante: el identificador `com.nutriai` no se puede cambiar después de la primera subida.
Si Play Console dice que ya está en uso, hay que cambiar `applicationId` en `app/build.gradle.kts`
antes de subir.

## Compilar firmado en tu ordenador (opcional)

Copia `keystore.properties.example` como `keystore.properties` en esta carpeta, rellénalo y ejecuta:

```bash
./gradlew :app:bundleRelease -Pnutriai.versionCode=1 -Pnutriai.versionName=1.0.0
```

`keystore.properties` está ignorado por git. Sin clave, `bundleRelease` falla a propósito
para no generar nunca un paquete de Play firmado con la clave de pruebas.
El APK de prueba (`assembleRelease`, release `nutriai-latest`) sigue usando la clave de pruebas.
