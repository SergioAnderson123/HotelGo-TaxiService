#!/usr/bin/env bash
# Despliegue LIVIANO: sube solo las clases y recursos de la aplicacion (unos cientos de KB) en vez del .jar completo
# (63 MB). Las librerias (BOOT-INF/lib) no cambian entre versiones, asi que se reutilizan las del .jar que ya esta en el
# servidor (/opt/hotelgo/hotelgo-taxi.jar, subido por deploy-ec2.sh).
#
# Uso (desde la raiz del proyecto, tras ./mvnw -DskipTests package):
#   KEY=/c/Users/sergi/iotpasswd.pem ./infra/deploy/deploy-rapido.sh
#
# Requisito: haber hecho antes UN despliegue completo (deploy-ec2.sh). Si cambias el pom.xml (dependencias nuevas),
# este script lo detecta y te pide hacer el despliegue completo.
# Conserva /etc/hotelgo.env. Es seguro repetirlo.

set -euo pipefail

EC2_HOST="${EC2_HOST:-35.173.39.26}"
EC2_USER="${EC2_USER:-ec2-user}"
KEY="${KEY:?Indica la llave: KEY=/c/Users/sergi/iotpasswd.pem}"
JAR="${JAR:-target/taxi-service-0.0.1-SNAPSHOT.jar}"

[ -f "$JAR" ] || { echo "No existe $JAR. Compila primero: ./mvnw -DskipTests package"; exit 1; }

SSH_OPTS="-i $KEY -o StrictHostKeyChecking=accept-new -o ServerAliveInterval=15"
SSH="ssh $SSH_OPTS $EC2_USER@$EC2_HOST"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "==> Preparando solo la aplicacion (sin librerias)"
# Python (viene con Git Bash/Windows) en vez de unzip: unzip de Git Bash no expande bien BOOT-INF/classes/*
PY="$(command -v python3 || command -v python)"
LIBS_LOCAL="$("$PY" -I - "$JAR" "$TMP/classes.tgz" <<'LOCAL'
import hashlib, io, sys, tarfile, zipfile
jar, salida = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(jar)
with tarfile.open(salida, 'w:gz') as t:
    for info in z.infolist():
        if info.filename.startswith('BOOT-INF/classes/') and not info.is_dir():
            ti = tarfile.TarInfo(info.filename)
            datos = z.read(info)
            ti.size = len(datos)
            ti.mode = 0o644
            t.addfile(ti, io.BytesIO(datos))
nombres = sorted(n for n in z.namelist() if n.startswith('BOOT-INF/lib/') and not n.endswith('/'))
print(hashlib.sha256(('\n'.join(nombres) + '\n').encode()).hexdigest())
LOCAL
)"
echo "    paquete: $(du -h "$TMP/classes.tgz" | cut -f1)"

echo "==> Comprobando que las librerias del servidor coinciden"
LIBS_REMOTO="$($SSH python3 - <<'REMOTE'
import hashlib, zipfile
z = zipfile.ZipFile('/opt/hotelgo/hotelgo-taxi.jar')
nombres = sorted(n for n in z.namelist() if n.startswith('BOOT-INF/lib/') and not n.endswith('/'))
print(hashlib.sha256(('\n'.join(nombres) + '\n').encode()).hexdigest())
REMOTE
)"
if [ "$LIBS_LOCAL" != "$LIBS_REMOTO" ]; then
  echo "Las dependencias cambiaron (pom.xml) o el servidor no tiene el .jar base."
  echo "Haz el despliegue completo una vez: KEY=$KEY ./infra/deploy/deploy-ec2.sh"
  exit 1
fi

echo "==> Subiendo"
scp $SSH_OPTS "$TMP/classes.tgz" "$EC2_USER@$EC2_HOST:/tmp/hotelgo-classes.tgz"

echo "==> Instalando y reiniciando"
$SSH 'bash -s' <<'REMOTE'
set -e
BASE=/opt/hotelgo/hotelgo-taxi.jar
NUEVO=/opt/hotelgo/app.nuevo
rm -rf "$NUEVO" && mkdir -p "$NUEVO"
# Se expande el .jar base (librerias, cargador y manifiesto) y se reemplazan solo las clases
python3 -m zipfile -e "$BASE" "$NUEVO"
rm -rf "$NUEVO/BOOT-INF/classes"
tar -xzf /tmp/hotelgo-classes.tgz -C "$NUEVO"
rm -f /tmp/hotelgo-classes.tgz
sudo systemctl stop hotelgo-taxi || true
rm -rf /opt/hotelgo/app.anterior
[ -d /opt/hotelgo/app ] && mv /opt/hotelgo/app /opt/hotelgo/app.anterior
mv "$NUEVO" /opt/hotelgo/app
sudo chown -R ec2-user:ec2-user /opt/hotelgo
sudo tee /etc/systemd/system/hotelgo-taxi.service >/dev/null <<'UNIT'
[Unit]
Description=HotelGo Taxi Service
After=network-online.target

[Service]
User=ec2-user
EnvironmentFile=/etc/hotelgo.env
WorkingDirectory=/opt/hotelgo
ExecStart=/usr/bin/java -Xmx512m -cp /opt/hotelgo/app org.springframework.boot.loader.launch.JarLauncher
Restart=on-failure
RestartSec=5

[Install]
WantedBy=multi-user.target
UNIT
sudo systemctl daemon-reload
sudo systemctl enable hotelgo-taxi
sudo systemctl start hotelgo-taxi
sleep 30
sudo systemctl --no-pager --lines=12 status hotelgo-taxi
REMOTE
echo "==> Listo. Comprueba: curl -s -o /dev/null -w '%{http_code}\n' https://amqhepkll7.execute-api.us-east-1.amazonaws.com/login-admin"
echo "    (si algo sale mal, la version anterior queda en /opt/hotelgo/app.anterior)"
