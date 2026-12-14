#!/usr/bin/env bash
# Recupera el acceso del superadmin en la nube: deja su clave igual a ADMIN_PASSWORD de /etc/hotelgo.env.
# Requiere que el servidor ya tenga la version con ADMIN_RESET_PASSWORD (desplegar antes con deploy-rapido.sh).
# Uso:  KEY=/c/Users/sergi/iotpasswd.pem ./infra/deploy/restablecer-superadmin.sh
set -euo pipefail
EC2_HOST="${EC2_HOST:-35.173.39.26}"
KEY="${KEY:?Indica la llave: KEY=/c/Users/sergi/iotpasswd.pem}"
SSH="ssh -i $KEY -o StrictHostKeyChecking=accept-new ec2-user@$EC2_HOST"

echo "==> Activando el restablecimiento y reiniciando"
$SSH 'sudo sed -i "/^ADMIN_RESET_PASSWORD=/d" /etc/hotelgo.env && echo "ADMIN_RESET_PASSWORD=true" | sudo tee -a /etc/hotelgo.env >/dev/null && sudo systemctl restart hotelgo-taxi'
echo "==> Esperando que arranque (45 s)"
sleep 45
echo "==> Quitando el restablecimiento (para que no se repita en cada arranque)"
$SSH 'sudo journalctl -u hotelgo-taxi --no-pager | grep -a "Clave del superadmin" | tail -1; sudo sed -i "/^ADMIN_RESET_PASSWORD=/d" /etc/hotelgo.env'
echo "==> Listo. Entra con ADMIN_EMAIL y ADMIN_PASSWORD de /etc/hotelgo.env."
