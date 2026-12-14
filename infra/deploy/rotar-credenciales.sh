#!/usr/bin/env bash
# Actualiza en la EC2 las contrasenas rotadas (RDS y/o Gmail) y reinicia el servicio.
#
# Uso (desde la raiz del proyecto):
#   KEY=~/.ssh/iotpasswd.pem ./infra/deploy/rotar-credenciales.sh
#
# Las contrasenas se piden por teclado (no se muestran, no quedan en el historial ni en la lista de procesos)
# y viajan por stdin al servidor: solo quedan en /etc/hotelgo.env (permisos 600). Deja vacio lo que no cambies.
# Orden: primero cambia la contrasena en AWS (RDS) o en Google (contrasena de aplicacion) y justo despues corre esto.

set -euo pipefail

EC2_HOST="${EC2_HOST:-35.173.39.26}"
EC2_USER="${EC2_USER:-ec2-user}"
KEY="${KEY:?Indica la llave: KEY=~/.ssh/iotpasswd.pem}"
SSH="ssh -i $KEY -o StrictHostKeyChecking=accept-new $EC2_USER@$EC2_HOST"

# Caracteres seguros para EnvironmentFile de systemd (sin comillas, espacios, \ ni $)
VALIDO='^[A-Za-z0-9._~@%^*+=-]{8,}$'

pedir() { # $1 = etiqueta ; imprime el valor o nada
  local v
  read -rsp "$1 (vacio = no cambiar): " v; echo >&2
  if [ -n "$v" ] && ! [[ "$v" =~ $VALIDO ]]; then
    echo "Valor no valido: minimo 8 caracteres y solo letras, numeros y . _ ~ @ % ^ * + = -" >&2
    exit 1
  fi
  printf '%s' "$v"
}

DB_NUEVA="$(pedir 'Nueva contrasena del RDS (usuario admin)')"
MAIL_NUEVA="$(pedir 'Nueva contrasena de aplicacion de Gmail')"

if [ -z "$DB_NUEVA" ] && [ -z "$MAIL_NUEVA" ]; then
  echo "Nada que cambiar."; exit 0
fi

echo "==> Actualizando /etc/hotelgo.env y reiniciando"
# Todo viaja por stdin: primero las dos asignaciones (con %q), luego el cuerpo del script remoto
{
  printf 'DB_NUEVA=%q\nMAIL_NUEVA=%q\n' "$DB_NUEVA" "$MAIL_NUEVA"
  cat <<'REMOTE'
set -e
cambiar() { # $1=clave  $2=valor nuevo
  [ -z "$2" ] && return 0
  sudo sed -i "/^#\? \?$1=/d" /etc/hotelgo.env
  printf '%s=%s\n' "$1" "$2" | sudo tee -a /etc/hotelgo.env >/dev/null
}
cambiar DB_PASSWORD "$DB_NUEVA"
cambiar MAIL_PASSWORD "$MAIL_NUEVA"
sudo chmod 600 /etc/hotelgo.env
sudo systemctl restart hotelgo-taxi
sleep 25
sudo systemctl is-active hotelgo-taxi
REMOTE
} | $SSH 'bash -s'
echo "==> Listo. Comprueba: https://amqhepkll7.execute-api.us-east-1.amazonaws.com/"
