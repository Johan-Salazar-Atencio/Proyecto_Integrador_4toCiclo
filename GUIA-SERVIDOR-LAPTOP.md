# Usar una laptop como servidor de PlantIA

Esta guía es para que **cualquier integrante** use su laptop (Windows) como servidor: la base de datos, Spring, Django y la web corren en la laptop, y el celular y el jurado se conectan a ella.

> Solo **una** laptop debe hacer de servidor a la vez. Cada laptop tiene su propia base de datos: lo que se registra en una no aparece en la otra (salvo que copies los datos, paso 5).

---

## Formas de hacerlo

| Forma | Quién puede entrar | Lo bueno | Lo malo |
|---|---|---|---|
| **A. Túnel de Cloudflare** (recomendada) | Cualquiera, desde cualquier red, con un enlace `https://…trycloudflare.com` | Gratis, sin cuenta, HTTPS, funciona en el celular del jurado | El enlace cambia al reiniciar el túnel (hay que recompilar el APK). Algunos WiFi de instituto lo bloquean: usar los datos del celular |
| **B. Misma red WiFi** | Solo quien esté en el mismo WiFi que la laptop | No depende de internet | Muchos WiFi de instituto aíslan los equipos entre sí. La IP de la laptop puede cambiar |
| **C. Cable USB** (`adb reverse`) | Un solo celular conectado por cable | No depende de ninguna red | Solo un celular, y con cable |
| **D. Servidor en la nube (VPS)** | Cualquiera, 24 horas | No depende de la laptop | Cuesta (≈ 4–10 $/mes) o requiere una cuenta gratuita difícil de conseguir. Ver `deploy/GUIA-DESPLIEGUE.md` |

Para la sustentación: **A**, con la laptop conectada al hotspot de un celular. **C** sirve de plan B si falla internet.

---

## 1. Programas que necesita la laptop

Abrir **PowerShell** y ejecutar (una sola vez):

```powershell
winget install --id Git.Git
winget install --id EclipseAdoptium.Temurin.21.JDK
winget install --id Python.Python.3.12
winget install --id OpenJS.NodeJS.LTS
winget install --id PostgreSQL.PostgreSQL.16
winget install --id Cloudflare.cloudflared
```

- Maven **no** hace falta: el proyecto trae `backend-spring-boot\mvnw.cmd`, que lo descarga solo la primera vez.
- Al instalar PostgreSQL te pide una clave para el usuario `postgres`: anótala.
- Para compilar el APK hace falta además **Android Studio** (o pedirle el APK a quien lo tenga, paso 7).
- Cerrar y volver a abrir PowerShell después de instalar, para que reconozca los programas.

## 2. Descargar el proyecto

```powershell
cd $HOME\Documents
git clone https://github.com/Johan-Salazar-Atencio/Proyecto_Integrador_4toCiclo.git
cd Proyecto_Integrador_4toCiclo
```

## 3. Crear la base de datos

```powershell
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -U postgres -h 127.0.0.1 -c "CREATE ROLE plantia LOGIN PASSWORD 'plantia';"
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -U postgres -h 127.0.0.1 -c "CREATE DATABASE plantia OWNER plantia;"
```

(Pide la clave del usuario `postgres` del paso 1.) Las tablas **no** se crean a mano: Spring las crea solo al arrancar (Flyway, migraciones V1–V37).

## 4. Preparar Django (motor de IA)

```powershell
cd backend-django
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
copy .env.example .env
notepad .env
```

En `.env` cambiar como mínimo:

```
DB_HOST=127.0.0.1
DB_PORT=5432
GEMINI_API_KEY=<clave de Gemini>
```

- La clave de Gemini es gratuita: https://aistudio.google.com/apikey (cada uno puede sacar la suya). **No subir `.env` a GitHub.**
- Sin clave, el escaneo responde un error: no inventa plantas.

```powershell
cd ..
```

> **No** ejecutes todavía `manage.py migrate`: va en el paso 6, **después** de que Spring cree las tablas. Si Django crea las suyas primero, Flyway toma la base como ya existente y no crea el esquema de PlantIA.

## 5. Datos: empezar de cero o copiar los de otra laptop

**Opción 1 · Empezar de cero.** La base arranca sin usuarios. Los jugadores se registran desde la app y el administrador se crea así (pide la clave dos veces, mínimo 12 caracteres):

```powershell
cd backend-django
.\.venv\Scripts\python.exe manage.py crear_admin --email admin@plantia.pe --nombre "Admin Plantia"
cd ..
```

> Hazlo **después** del primer arranque del paso 6 y del `migrate`, cuando ya existen las tablas.

**Opción 2 · Copiar los datos de la laptop que ya tiene todo** (usuarios, plantas, eventos, imágenes). En la laptop **de origen**:

```powershell
& "C:\Program Files\PostgreSQL\18\bin\pg_dump.exe" -U plantia -h 127.0.0.1 -Fc -f plantia.dump plantia
```

(la clave es `plantia`; cambia `18` por la versión instalada). Pasar a la laptop nueva el archivo `plantia.dump` **y la carpeta** `backend-spring-boot\storage` (fotos de los escaneos e imágenes de los eventos, que no están en GitHub). En la laptop **nueva**, antes del paso 6:

```powershell
& "C:\Program Files\PostgreSQL\16\bin\pg_restore.exe" -U plantia -h 127.0.0.1 -d plantia --no-owner --clean --if-exists plantia.dump
```

y copiar `storage` dentro de `backend-spring-boot\`. Las cuentas y claves son las mismas que en la laptop de origen.

## 6. Encender todo y publicarlo (forma A)

Desde la carpeta del proyecto:

```powershell
powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1
```

El script comprueba PostgreSQL, arranca Django, Spring y la web (la primera vez tarda: descarga Maven y las dependencias), abre el túnel y muestra el enlace:

```
PlantIA publica en:  https://xxxx-xxxx-xxxx.trycloudflare.com
```

- Ese enlace abre la web; el panel de administración está en `…/admin`.
- El enlace queda copiado y guardado en `tunel-url.txt`.

**Solo la primera vez**, con todo ya encendido (Spring ya creó las tablas), crear las tablas propias de Django y, si empezaste de cero, el administrador (paso 5, opción 1):

```powershell
cd backend-django
.\.venv\Scripts\python.exe manage.py migrate --run-syncdb
cd ..
```
- Para apagar todo: `powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1 -Detener`

## 7. La app móvil

El APK lleva la dirección del servidor dentro, así que **cada enlace nuevo necesita un APK nuevo**:

```powershell
cd mobile-kotlin
.\gradlew.bat assembleDebug -PapiBaseUrl=https://xxxx-xxxx-xxxx.trycloudflare.com/
```

El APK queda en `mobile-kotlin\app\build\outputs\apk\debug\app-debug.apk`. Pasarlo al celular e instalarlo (si avisa, desinstalar antes la versión anterior).

Sin Android Studio en la laptop: enviar el enlace a quien sí lo tenga para que compile el APK.

---

## Forma B · Misma red WiFi (sin túnel)

1. Ver la IP de la laptop: `ipconfig` → "Dirección IPv4" (por ejemplo `192.168.1.50`).
2. Abrir los puertos en el firewall (PowerShell **como administrador**):
   ```powershell
   New-NetFirewallRule -DisplayName "PlantIA 8080" -Direction Inbound -Protocol TCP -LocalPort 8080 -Action Allow
   New-NetFirewallRule -DisplayName "PlantIA 5173" -Direction Inbound -Protocol TCP -LocalPort 5173 -Action Allow
   ```
3. Encender todo con el script del paso 6 (si el túnel no conecta en esa red, no importa: los servicios quedan encendidos).
4. Para la web desde otros equipos, reiniciar Vite escuchando en la red: en `frontend-react`, `npx vite --host 0.0.0.0 --port 5173` → abrir `http://192.168.1.50:5173`.
5. APK: `.\gradlew.bat assembleDebug -PapiBaseUrl=http://192.168.1.50:8080/`

## Forma C · Cable USB (un celular)

Con el celular en modo depuración USB y conectado:

```powershell
adb reverse tcp:8080 tcp:8080
cd mobile-kotlin
.\gradlew.bat assembleDebug -PapiBaseUrl=http://127.0.0.1:8080/
```

`tunel-plantia.ps1` vuelve a conectar el `adb reverse` si se desconecta el cable.

---

## Mientras hace de servidor

- **Enchufada y sin suspenderse.** En PowerShell como administrador: `powercfg /change standby-timeout-ac 0` (para volver a como estaba: `powercfg /change standby-timeout-ac 15`).
- **No cerrar sesión de Windows** ni apagar la laptop: se cae la app para todos.
- Si cambias de red (por ejemplo del WiFi al hotspot), vuelve a ejecutar `iniciar-tunel.ps1`: saldrá un enlace nuevo y habrá que recompilar el APK.

## Problemas comunes

| Síntoma | Causa | Solución |
|---|---|---|
| El enlace da **error 530** | La red bloquea el puerto 7844 que usa el túnel (pasa en WiFi de institutos) | Conectar la laptop al hotspot de un celular y volver a ejecutar el script |
| `PostgreSQL no responde en 5432` | El servicio de PostgreSQL está apagado | Servicios de Windows → `postgresql-x64-16` → Iniciar |
| `No responden: …8080` | Spring falló al arrancar | Ver `%TEMP%\plantia-tunel\spring.err.log` (suele ser Java viejo: instalar el JDK 21) |
| El escaneo devuelve "Planta desconocida" | Django apagado o sin clave de Gemini | Revisar `GEMINI_API_KEY` en `backend-django\.env` |
| Gemini responde 429/503 | Límite o saturación del plan gratuito | Esperar un minuto; el motor prueba otros modelos solo |
| La app del celular no conecta | El APK apunta a un enlace viejo | Recompilar el APK con el enlace actual (paso 7) |
