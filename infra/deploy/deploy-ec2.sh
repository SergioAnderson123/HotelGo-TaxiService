#!/usr/bin/env bash
# Despliega HotelGo Taxi Service en la EC2 y lo conecta al RDS MySQL.
#
# Uso (desde la raiz del proyecto, con el .jar ya compilado: ./mvnw -DskipTests package):
#   KEY=~/.ssh/iotpasswd.pem ./infra/deploy/deploy-ec2.sh
#
# La contrasena del RDS NO se guarda en el repo ni en este script: se pide por
# teclado y queda solo en /etc/hotelgo.env del servidor (permisos 600).

set -euo pipefail

EC2_HOST="${EC2_HOST:-35.173.39.26}"
EC2_USER="${EC2_USER:-ec2-user}"
KEY="${KEY:?Indica la llave: KEY=~/.ssh/iotpasswd.pem}"
RDS_HOST="${RDS_HOST:-database-iot.cbao4i8q2eof.us-east-1.rds.amazonaws.com}"
RDS_USER="${RDS_USER:-admin}"
DB_NAME="${DB_NAME:-hotelgo_taxi}"
JAR="${JAR:-target/taxi-service-0.0.1-SNAPSHOT.jar}"

SSH="ssh -i $KEY -o StrictHostKeyChecking=accept-new $EC2_USER@$EC2_HOST"

echo "==> Subiendo $JAR"
scp -i "$KEY" -o StrictHostKeyChecking=accept-new "$JAR" "$EC2_USER@$EC2_HOST:/tmp/hotelgo-taxi.jar"

echo "==> Instalando Java 17 y preparando el servicio"
$SSH 'bash -s' <<'REMOTE'
set -e
command -v java >/dev/null 2>&1 || sudo dnf install -y java-17-amazon-corretto-headless
sudo mkdir -p /opt/hotelgo
sudo mv /tmp/hotelgo-taxi.jar /opt/hotelgo/hotelgo-taxi.jar
sudo chown -R ec2-user:ec2-user /opt/hotelgo
sudo tee /etc/systemd/system/hotelgo-taxi.service >/dev/null <<'UNIT'
[Unit]
Description=HotelGo Taxi Service
After=network-online.target

[Service]
User=ec2-user
EnvironmentFile=/etc/hotelgo.env
ExecStart=/usr/bin/java -Xmx512m -jar /opt/hotelgo/hotelgo-taxi.jar
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
UNIT
sudo systemctl daemon-reload
REMOTE

if $SSH 'test -f /etc/hotelgo.env'; then
  echo "==> /etc/hotelgo.env ya existe, se conserva"
else
  # Si RDS_PASS viene en el entorno se usa; si no, se pide por teclado.
  if [ -z "${RDS_PASS:-}" ]; then read -rsp "Contrasena del usuario '$RDS_USER' del RDS: " RDS_PASS; echo; fi
  # La contrasena viaja por stdin (no queda en el historial ni en la lista de procesos).
  ADMIN_PASS="$(openssl rand -base64 12 | tr -d '/+=')"
  {
    echo "SERVER_PORT=8080"
    echo "JWT_SECRET=$(openssl rand -hex 32)"
    echo "JWT_PROTECT_ALL_API=true"
    echo "ADMIN_EMAIL=superadmin@hotelgo.com"
    echo "ADMIN_PASSWORD=$ADMIN_PASS"
    echo "# MAIL_USERNAME="
    echo "# MAIL_PASSWORD="
    echo "SPRING_DATASOURCE_URL=jdbc:mysql://$RDS_HOST:3306/$DB_NAME?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true"
    echo "DB_USER=$RDS_USER"
    echo "DB_PASSWORD=$RDS_PASS"
    echo "PUBLIC_URL=${PUBLIC_URL:-}"
    echo "APP_URL=${PUBLIC_URL:-http://$EC2_HOST:8080}"
    [ -n "${PUBLIC_URL:-}" ] && echo "SERVER_SERVLET_SESSION_COOKIE_SECURE=true"
    echo "FIREBASE_PROJECT_ID=hotelgo-89e15"
    # Notificaciones push: URL de la Lambda notificar-fcm y su secreto (ver infra/lambda/notificar-fcm/README.md)
    echo "# PUSH_RELAY_URL="
    echo "# PUSH_RELAY_SECRET="
    # Fase 5: secreto de la cabecera X-Origin-Verify (configurar primero el API Gateway)
    echo "# ORIGIN_VERIFY_SECRET="
    # Fase 4: fotos en S3 (ver infra/lambda/procesar-foto/README.md)
    echo "# FOTOS_RELAY_URL="
    echo "# FOTOS_RELAY_SECRET="
    echo "# FOTOS_BASE_URL=https://hotelgo-fotos-058264519009.s3.us-east-1.amazonaws.com"
    # Login/registro con Firebase: completar FIREBASE_API_KEY, FIREBASE_PROJECT_ID, etc.
    echo "# FIREBASE_API_KEY="
    echo "# FIREBASE_AUTH_DOMAIN="
    echo "# FIREBASE_PROJECT_ID="
  } | $SSH 'sudo tee /etc/hotelgo.env >/dev/null && sudo chmod 600 /etc/hotelgo.env && sudo chown ec2-user:ec2-user /etc/hotelgo.env'
  unset RDS_PASS
  echo "==> Superadmin inicial: superadmin@hotelgo.com / $ADMIN_PASS  (anotala y cambiala)"
fi

echo "==> Arrancando"
$SSH 'sudo systemctl enable hotelgo-taxi && sudo systemctl restart hotelgo-taxi && sleep 30 && sudo systemctl --no-pager --lines=15 status hotelgo-taxi'
echo "==> Listo: http://$EC2_HOST:8080"
