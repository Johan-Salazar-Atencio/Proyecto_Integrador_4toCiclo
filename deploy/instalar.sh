#!/usr/bin/env bash
# Instala y arranca PlantIA en un Ubuntu recien creado (Oracle Cloud Always Free u otro VPS).
#   git clone -b rama-de-jose https://github.com/Johan-Salazar-Atencio/Proyecto_Integrador_4toCiclo.git plantia
#   bash plantia/deploy/instalar.sh
# Se puede repetir sin miedo: no toca un .env que ya exista y solo reconstruye lo que cambio.
set -euo pipefail
cd "$(dirname "$0")"

echo "== 1/4 Cortafuegos: abrir 80 y 443 (el Ubuntu de Oracle los bloquea; en otros VPS no estorba) =="
for puerto in 80 443; do
  # -I sin numero = al principio: vale aunque la tabla este vacia (Contabo, Hetzner...)
  sudo iptables -C INPUT -p tcp --dport "$puerto" -j ACCEPT 2>/dev/null \
    || sudo iptables -I INPUT -m state --state NEW -p tcp --dport "$puerto" -j ACCEPT
done
sudo netfilter-persistent save >/dev/null 2>&1 || true

echo "== 2/4 Docker =="
if ! command -v docker >/dev/null || ! sudo docker compose version >/dev/null 2>&1; then
  sudo apt-get update -q
  sudo apt-get install -y -q docker.io docker-compose-v2
fi

echo "== 3/4 Configuracion (.env) =="
if [ -f .env ]; then
  echo ".env ya existe: se deja como esta"
else
  ip=$(curl -fsS https://api.ipify.org)
  dominio="${ip//./-}.sslip.io"
  read -rsp "Pega tu clave de Gemini (Google AI Studio) y pulsa Enter: " gemini; echo
  sed -e "s|^DOMINIO_API=.*|DOMINIO_API=$dominio|" \
      -e "s|^DB_PASSWORD=.*|DB_PASSWORD=$(openssl rand -hex 32)|" \
      -e "s|^DJANGO_SECRET_KEY=.*|DJANGO_SECRET_KEY=$(openssl rand -hex 32)|" \
      -e "s|^IA_CLAVE_INTERNA=.*|IA_CLAVE_INTERNA=$(openssl rand -hex 32)|" \
      -e "s|^GEMINI_API_KEY=.*|GEMINI_API_KEY=$gemini|" \
      .env.example > .env
  chmod 600 .env
  echo "Creado .env con claves aleatorias. Direccion del API: $dominio"
fi

echo "== 4/4 Construir y arrancar (la primera vez tarda 5-10 min) =="
sudo docker compose up -d --build

dominio=$(grep '^DOMINIO_API=' .env | cut -d= -f2)
echo "Esperando a que Spring responda en https://$dominio/api/health ..."
for _ in $(seq 1 60); do
  if curl -fsS "https://$dominio/api/health" >/dev/null 2>&1; then
    echo
    echo "LISTO: https://$dominio"
    echo "Pon ese dominio en frontend-react/vercel.json (3 veces) y en la app movil."
    echo "Crea el admin:  sudo docker compose exec django python manage.py crear_admin --email TU_CORREO --nombre \"Admin PlantIA\""
    exit 0
  fi
  sleep 5
done
echo "Aun no responde. Revisa:  sudo docker compose ps  y  sudo docker compose logs --tail 80 spring caddy"
exit 1
