# Desplegar PlantIA gratis (Oracle Cloud + Vercel)

## Opción rápida: túnel desde tu PC (0 €, para presentaciones)

Publica la PlantIA que corre en tu PC en una dirección `https://xxxx.trycloudflare.com`. No necesita cuenta ni pago.

```powershell
powershell -ExecutionPolicy Bypass -File iniciar-tunel.ps1
```

El script hace todo esto:
- comprueba PostgreSQL;
- arranca Django, Spring y la web si no estaban encendidos;
- abre el túnel;
- comprueba que responde desde internet;
- deja la dirección en el portapapeles y en `tunel-url.txt`.

Para apagar todo, ejecuta el mismo script con `-Detener`.

- La PC tiene que estar encendida y sin suspenderse mientras alguien use la dirección.
- La dirección **cambia cada vez** que se reinicia el túnel. La app móvil hay que recompilarla con la nueva dirección:
  `./gradlew :app:assembleDebug -PapiBaseUrl=https://xxxx.trycloudflare.com/`.
- Necesita `cloudflared`. Si no está instalado: `winget install --id Cloudflare.cloudflared`.

Para que funcione con la PC apagada, usa el servidor descrito abajo.

| Pieza | Dónde | Coste |
|---|---|---|
| Spring + Django + PostgreSQL + Caddy (HTTPS) | Máquina Oracle Cloud "Always Free" con `docker compose` | 0 € |
| Web React | Vercel (plan Hobby) | 0 € |
| Dirección del API | `IP-CON-GUIONES.sslip.io` (gratis, sin registrar nada) o tu dominio | 0 € |
| IA | Gemini en nivel gratuito, **sin facturación activada** | 0 € |

La web en Vercel reenvía `/api`, `/files` y `/django` al servidor, igual que hace Vite en desarrollo, así que el código no cambia.

---

## 1. Crear la máquina en Oracle (lo haces tú)

1. Crea la cuenta en cloud.oracle.com. Pide tarjeta solo para verificar. **No aceptes el "Upgrade to Pay As You Go".**
2. En *Billing → Budgets*, crea un presupuesto de 1 € con alerta por correo.
3. *Compute → Instances → Create instance*:
   - Imagen: **Ubuntu 24.04**.
   - Shape: **VM.Standard.A1.Flex (Ampere)**, con 2 OCPU y 12 GB. Tiene que salir la etiqueta "Always Free eligible".
     Si sale *Out of capacity*, prueba con otro *Availability Domain* o vuelve a intentarlo más tarde.
   - Descarga la clave SSH que te ofrece (o sube la tuya).
4. Apunta la **IP pública** de la instancia.
5. Abre los puertos 80 y 443:
   1. Entra en *Instancia → Subnet → Security List → Add Ingress Rules*.
   2. Pon Source `0.0.0.0/0`, protocolo TCP y puertos de destino `80,443`.

## Atajo: pasos 2 y 3 con un solo script

Conéctate por SSH (`ssh -i tu-clave.key ubuntu@IP`) y ejecuta:

```bash
sudo apt-get install -y git
git clone -b rama-de-jose https://github.com/Johan-Salazar-Atencio/Proyecto_Integrador_4toCiclo.git plantia
bash plantia/deploy/instalar.sh
```

El script hace todo esto por ti:

- abre los puertos del cortafuegos;
- instala Docker;
- crea el `.env` con claves aleatorias y la dirección `IP-con-guiones.sslip.io`. Solo te pide la clave de Gemini, y lo que pegas no se ve en pantalla;
- arranca todo y espera a que responda.

Al terminar, te dice el dominio y el comando para crear el admin. Después sigue en el paso 4.

Si prefieres hacerlo a mano, sigue los pasos 2 y 3.

## 2. Preparar el servidor

Conéctate por SSH: `ssh -i tu-clave.key ubuntu@IP`.

```bash
# El Ubuntu de Oracle trae un cortafuegos propio que bloquea 80/443
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
sudo netfilter-persistent save

sudo apt update && sudo apt install -y docker.io docker-compose-v2 git
sudo usermod -aG docker ubuntu   # sal y vuelve a entrar por SSH para que surta efecto
```

## 3. Subir y arrancar PlantIA

```bash
git clone -b rama-de-jose https://github.com/Johan-Salazar-Atencio/Proyecto_Integrador_4toCiclo.git plantia
cd plantia/deploy
cp .env.example .env
nano .env
```

Rellena el `.env`:

- `DOMINIO_API`: tu IP con guiones + `.sslip.io`. Por ejemplo, si la IP es `140.238.1.2`, pon `140-238-1-2.sslip.io`.
- `DB_PASSWORD`, `DJANGO_SECRET_KEY` e `IA_CLAVE_INTERNA`: genera cada una con `openssl rand -hex 32`.
- `GEMINI_API_KEY`: tu clave de Google AI Studio.
- `CORS_ORIGENES`: la dirección que te dé Vercel. Si aún no la sabes, déjala como está y cámbiala después.

Arranca todo. La primera vez tarda unos 5–10 minutos porque compila Spring:

```bash
docker compose up -d --build
docker compose ps                 # los 4 servicios en "running"
docker compose logs -f spring     # Ctrl+C para salir; esperar "Started"
curl https://TU_DOMINIO_API/api/health
```

Spring crea las tablas con Flyway al arrancar, y la base nueva viene sin usuarios. Para crear el administrador, escribe tú la clave cuando te la pida (mínimo 12 caracteres):

```bash
docker compose exec django python manage.py crear_admin --email tu-correo@ejemplo.com --nombre "Admin PlantIA"
```

## 4. Publicar la web en Vercel

1. En `frontend-react/vercel.json`, cambia las 3 apariciones de `DOMINIO_API` por tu dominio del API (por ejemplo `140-238-1-2.sslip.io`). Haz commit y súbelo.
2. Entra en vercel.com con tu cuenta de GitHub y elige *Add New → Project*.
   - Vercel solo importa repos de cuentas donde puede instalarse. Si el repo es de otra persona, haz un **fork** a tu cuenta e importa el fork.
3. Configura el proyecto:
   - **Root Directory**: `frontend-react`.
   - Framework: Vite (lo detecta solo).
4. Pulsa *Deploy* y te dará `https://algo.vercel.app`.
5. Pon esa dirección en `CORS_ORIGENES` del `.env` del servidor y aplica el cambio con `docker compose up -d`.

## 5. App móvil apuntando al servidor

En `mobile-kotlin/local.properties`:

```
plantia.api.baseUrl=https://TU_DOMINIO_API/
```

Después compila el APK como siempre (`./gradlew :app:assembleDebug`).

## 6. Dominio bonito (opcional, gratis)

Con DigitalPlat (`plantia.dpdns.org`):

- Para la web, añade el dominio en Vercel (*Settings → Domains*) y crea el `CNAME` que te indique.
- Para el API, crea un registro `A` `api.plantia.dpdns.org` apuntando a la IP de Oracle.
- Cambia `DOMINIO_API` en el `.env` y en `vercel.json`, y vuelve a ejecutar `docker compose up -d`. Caddy saca el certificado nuevo solo.

## Mantenimiento

| Qué | Comando (en `plantia/deploy`) |
|---|---|
| Actualizar a la última versión | `git pull && docker compose up -d --build` |
| Ver errores | `docker compose logs --tail 100 spring` (o `django`, `caddy`) |
| Copia de la base | `docker compose exec postgres pg_dump -U plantia plantia > respaldo-$(date +%F).sql` |
| Reiniciar todo | `docker compose restart` |

Solo Caddy (80/443) queda abierto a internet. PostgreSQL, Spring y Django viven en la red interna de Docker. El motor de IA (`/django/api/ia/*`) y el admin de Django responden 404 desde fuera.
