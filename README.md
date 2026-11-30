# Plantia 🌱

App integral de cuidado de plantas: app móvil nativa (Kotlin), web de usuario + panel de administración (React) y dos backends conectados a una base PostgreSQL común. Con una foto, la IA identifica la planta y da sus cuidados (incluida la toxicidad para mascotas); luego la planta pasa a un jardín virtual en pixel art que crece, se marchita o se recupera según cómo se la cuide.

## Arquitectura general

```
                       ┌────────────────────┐
   App móvil  ─────────┤   SPRING BOOT 8080 │────► PostgreSQL "plantia" (5432)
   (Kotlin, /api/v1)   │   API de la app    │      (Flyway: esquema V1–V37)
                       └─────────┬──────────┘
                                 │ llama a (POST /api/ia/identificar, X-Ia-Clave)
                       ┌─────────▼──────────┐
   Web React ──────────┤   DJANGO 8000      │────► misma BD (lectura + escritura del panel admin)
   (5173) /api → 8080  │   Motor IA + admin │      Motores: OpenAI → WebUI → Gemini → Local
           /django → 8000                        WebUI institucional: 192.168.17.11:3000
```

**Reparto de responsabilidades**

| Componente | Backend | Uso |
|---|---|---|
| App móvil (cuenta, escaneo, colección, jardín, eventos, misiones, logros, tienda) | Spring Boot `/api/v1` | Real |
| Web de usuario (las mismas pantallas que el móvil) | Spring Boot `/api/v1` vía proxy Vite | Real |
| Panel admin (dashboard, catálogo, eventos, misiones, logros, tienda, parámetros del juego) | Django `/api/admin/…` vía proxy Vite | Real (lectura y escritura) |
| Motor IA (identificar y generar cuidados) | Django `/api/ia/…` | Solo lo usa Spring |

La autenticación usa `X-User-Id` + `X-Session-Token` (igual en web y móvil): el token se obtiene con `POST /api/v1/auth/login`, caduca a los 30 días y en la BD solo se guarda su hash (SHA-256). Las contraseñas van con BCrypt y el login se frena tras 5 intentos fallidos. El panel admin usa su propia sesión (`X-Admin-Id` + `X-Admin-Token`, rol ADMIN). El motor IA solo lo puede usar Spring (ver `IA_CLAVE_INTERNA`); el proxy de Vite y Caddy no lo publican.

## Cómo correr cada pieza

> Atajo en Windows: `powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1` levanta Django, Spring y la web (los que falten) y además los publica en internet con un túnel de Cloudflare (ver [Despliegue](#despliegue)). Paso a paso: `GUIA-INICIO.md`.

### 1. Base de datos (PostgreSQL 5432)
- BD: `plantia`, usuario/contraseña: `plantia/plantia`
- Flyway aplica las migraciones de `db/migration/` (V1–V37) automáticamente al arrancar Spring Boot
- Documentación del esquema: `DOCUMENTACION-BD.md`

### 2. Spring Boot — API de la app
```bash
cd backend-spring-boot
mvn spring-boot:run        # puerto 8080
```
- Saludo: `GET /api/health` → `{"status":"ok"}`
- Variables: `DB_URL`, `IA_BASE_URL` (usar `http://127.0.0.1:8000`, no `localhost`), `IA_CLAVE_INTERNA` (misma clave que en Django), opcionales `SQL_LOG=true`, `LOG_LEVEL=DEBUG`
- Contrato de la app verificado por `ContratoMovilTest` (DTOs = modelos del móvil)

### 3. Django — motor IA + servicios admin
```bash
cd backend-django
pip install -r requirements.txt   # (primera vez)
python manage.py runserver 127.0.0.1:8000 --noreload
```
- Saludo: `GET /api/health`
- Endpoints IA: `POST /api/ia/identificar` (multipart, campo `imagen`), `POST /api/ia/cuidados`
- Config en `.env`: `GEMINI_API_KEY`, `WEBUI_*` (motor institucional), `IA_PROVIDER`, `IA_CLAVE_INTERNA`

**Cadena de motores IA** (`ia_engine/providers/factory.py`): OpenAI → WebUI → Gemini → Local, con circuit breaker de 60 s: si uno falla, responde el siguiente. `mock` solo se usa si se pide a propósito. El WebUI institucional (`192.168.17.11:3000`) tiene un timeout corto para pasar rápido a Gemini fuera de la red del instituto.

### 4. Web React
```bash
cd frontend-react
npm install        # primera vez
npm run dev        # http://localhost:5173
```
- El proxy de `vite.config.js` reenvía `/api` y `/files` a Spring (8080) y `/django` a Django (8000), salvo `/django/api/ia` y `/django/admin`, que no se publican.
- Panel de administración: `http://localhost:5173/admin`
- Galería de las plantas pixel art (todas las formas, especies y etapas): `http://localhost:5173/demo-planta`

### 5. App móvil
```bash
cd mobile-kotlin
./gradlew assembleDebug -PapiBaseUrl=https://<servidor-o-tunel>/ -PapiFallbackUrls=http://192.168.1.70:8080/,http://127.0.0.1:8080/
```
- La dirección del API sale de `-PapiBaseUrl`; si no se pasa, de `plantia.api.baseUrl` en `local.properties`; si tampoco, del emulador (`10.0.2.2`). `-PapiFallbackUrls` / `plantia.api.fallbackUrls` son las de respaldo (red local).
- **Túnel USB**: `adb reverse tcp:8080 tcp:8080`. El script `tunel-plantia.ps1` lo restablece si se desconecta el cable.
- Firewall: regla TCP 8080 (`Plantia API 8080`) para la vía WiFi.
- APK de depuración: `app/build/outputs/apk/debug/app-debug.apk`.

## Usuarios

La base no trae usuarios de prueba: la migración V33 borra los que sembraban V3/V4/V9. Los jugadores se registran desde la app y el administrador se crea con `python manage.py crear_admin --email <correo>` (ver `GUIA-INICIO.md`).

## Funcionalidades

- **Escaneo con IA**: foto → especie, confianza, cuidados en tarjetas (riego, luz, suelo, plagas) y aviso de toxicidad.
- **Colección e invernadero**: plantas escaneadas y digitales, apodos, baúl (tope de 12 plantas activas).
- **Jardín virtual en pixel art**: el agua baja 4 %/h y la luz 3 %/h; regar y dar luz suman 20 %; abonar da +10 % de salud (máximo 3 veces al día). Crece en 6 etapas.
- **Especies con dibujo propio**: cantuta, quina, puya de Raimondi, wakanki, huarango, ichu, queñua, lúcuma, aguaymanto, quinua, chancapiedra, matico, molle, lengua de suegra, sábila y helecho espada. Django las reconoce por el nombre científico (`ia_engine/providers/base.py`, `ESPECIES_PIXEL`); el resto se dibuja según su forma genérica.
- **Eventos climáticos por región** (helada, huayco, ola de calor, plaga): proteger la planta, daño, 24 h de recuperación y revivir (250 hojas o fertilizante reforzado).
- **Gamificación**: misiones diarias, niveles y XP, logros, tienda de macetas, invernaderos y fertilizantes.
- **Panel admin**: estadísticas, últimos escaneos con toxicidad, catálogo, eventos, misiones, logros, tienda y parámetros del juego.

## Pruebas

| Pieza | Comando | Tests |
|---|---|---|
| Spring | `mvn test` (con JDK 21; Mockito no corre en Java 26) | ~312 (36 requieren PostgreSQL) |
| Django | `DB_ENGINE=sqlite3 python manage.py test ia_engine catalog` | 207 |
| Móvil | `./gradlew testDebugUnitTest` | 253 |
| Web | `npm run build` y `node --test src/pages/user/jardin/animo.test.js` | 45 |

`PlantaPixel64Test` (móvil) comprueba que el motor de plantas de Kotlin dibuja pixel a pixel lo mismo que el de la web. Si se cambia `plantaPixelSprites.js`: `node scripts/arte/huellas_planta64.mjs` y portar el cambio a `MotorPlanta64.kt`.

## Despliegue

- **Una laptop del equipo como servidor** (paso a paso, desde cero): `GUIA-SERVIDOR-LAPTOP.md`.
- **En un servidor (VPS Ubuntu)**: `deploy/GUIA-DESPLIEGUE.md`. Copiar `deploy/.env.example` a `deploy/.env` y ejecutar `deploy/instalar.sh`, que instala Docker y levanta PostgreSQL, Spring, Django y Caddy (HTTPS automático) con `docker compose`.
- **Web en Vercel** (opcional): `frontend-react/vercel.json` reenvía `/api` al servidor.
- **Sin servidor, desde la PC** (gratis): `iniciar-tunel.ps1` publica la app con un túnel de Cloudflare y deja la dirección en `tunel-url.txt`; con esa dirección se compila el APK (`-PapiBaseUrl`). La dirección cambia cada vez que se reinicia el túnel. El túnel necesita salida al puerto 7844: algunos WiFi de institutos lo bloquean (usar los datos del celular). Para apagar: `iniciar-tunel.ps1 -Detener`.

## Estado actual

| Pieza | Estado |
|---|---|
| Spring Boot 8080 | ✅ Funcionando |
| Django 8000 | ✅ Funcionando |
| IA de identificación | ✅ Funcional (Gemini; WebUI solo en la red institucional) |
| Esquema BD | ✅ Flyway V1–V37 |
| Web usuario (React) | ✅ Todo contra Spring |
| Panel admin (React + Django) | ✅ Lectura y escritura reales |
| Autenticación (sesiones con token) | ✅ Hecha (caducidad de 30 días, freno de intentos) |
| Móvil Android | ✅ Misma experiencia que la web |
| Despliegue | ✅ Docker + Caddy documentado; túnel de Cloudflare para la demo |

## Convenciones de trabajo

- Los DTOs del API móvil viven únicamente en `backend-spring-boot/src/main/java/com/plantia/dto/` (contract test: `ContratoMovilTest`)
- Ramas de trabajo del equipo: `feat/...`, `chore/...`; `main` se integra por PR
- Migraciones de BD: siempre SQL nuevo en `db/migration/V{n}__descripcion.sql`, nunca editar scripts aplicados
- Todo recurso con `{id}` comprueba que es del usuario (404 si no); errores como `{"error": "..."}`
