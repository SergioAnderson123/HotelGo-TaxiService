# Lambda `notificar-fcm`

Relay de notificaciones push: Spring (EC2) → **esta Lambda** → Firebase Cloud Messaging → celular.
Es la única pieza que guarda la credencial de Firebase; la EC2 no tiene ninguna clave de FCM.

## Probar el código (sin AWS ni Firebase)

```bash
python -m unittest test_lambda_function.py
```

## Empaquetar

```bash
python build.py        # genera dist/notificar-fcm.zip (~6 MB, para Linux x86_64 / Python 3.12)
```

## Crear la función en la consola de AWS (Learner Lab)

1. **Lambda → Crear función → Crear desde cero**: nombre `notificar-fcm`, runtime **Python 3.12**, arquitectura **x86_64**.
2. **Permisos**: "Usar un rol existente" → **`LabRole`** (en el laboratorio no se pueden crear roles).
3. **Código → Cargar desde → archivo .zip** → `dist/notificar-fcm.zip`. El *handler* es `lambda_function.lambda_handler`.
4. **Configuración → General**: memoria 256 MB, tiempo de espera 30 s.
5. **Configuración → Variables de entorno**:
   - `PUSH_SECRET` = un secreto largo y aleatorio (el mismo que irá en la EC2 como `PUSH_RELAY_SECRET`). Genera uno con `openssl rand -hex 32`.
   - `FCM_SERVICE_ACCOUNT` = el contenido del JSON de la cuenta de servicio de Firebase.
     *Alternativa:* guárdalo como parámetro `SecureString` de SSM y pon `FCM_SERVICE_ACCOUNT_PARAM` = su nombre (el `LabRole` debe poder leerlo).
6. **Configuración → URL de la función → Crear**: tipo de autenticación **NONE** (la protege la cabecera `X-Push-Secret`). Copia la URL.

### Si tu organización de Google no permite crear claves (ruta sin clave)

Si Firebase responde *"No se permite crear claves en esta cuenta de servicio"* (política de la organización), no hay clave
que pegar: la Lambda se identifica ante Google con su propio rol de AWS (**Workload Identity Federation**). Se hace una vez,
en **Cloud Shell** de Google Cloud (proyecto `hotelgo-89e15`), con el ID de 12 dígitos de tu cuenta de AWS:

```bash
PROJECT=hotelgo-89e15
SA=firebase-adminsdk-fbsvc@hotelgo-89e15.iam.gserviceaccount.com
AWS_ACCOUNT=<12 dígitos>
PN=$(gcloud projects describe $PROJECT --format='value(projectNumber)')

gcloud iam workload-identity-pools create aws-lambda --project=$PROJECT --location=global --display-name="AWS Lambda"
gcloud iam workload-identity-pools providers create-aws aws-prov --project=$PROJECT --location=global \
  --workload-identity-pool=aws-lambda --account-id=$AWS_ACCOUNT \
  --attribute-mapping="google.subject=assertion.arn,attribute.aws_role=assertion.arn.extract('assumed-role/{role_name}/')"
gcloud iam service-accounts add-iam-policy-binding $SA --project=$PROJECT --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$PN/locations/global/workloadIdentityPools/aws-lambda/attribute.aws_role/LabRole"
gcloud iam workload-identity-pools create-cred-config \
  projects/$PN/locations/global/workloadIdentityPools/aws-lambda/providers/aws-prov \
  --service-account=$SA --aws --output-file=cred.json && cat cred.json
```

`cred.json` **no es un secreto** (solo dice a quién suplantar y cómo probarlo): su contenido va en la variable
`FCM_SERVICE_ACCOUNT` de la Lambda (el código detecta `"type": "external_account"`). Opcional: `FCM_PROJECT_ID`
(por defecto `hotelgo-89e15`).

> **La cuenta de servicio de Firebase** (con clave) se genera en la consola de Firebase: *Configuración del proyecto → Cuentas de
> servicio → Generar nueva clave privada*. Es una credencial: pégala solo en la Lambda (o en SSM), **nunca** en el repo
> ni en un chat.

## Conectarla con Spring (EC2)

En `/etc/hotelgo.env` de la EC2:

```
PUSH_RELAY_URL=<URL de la función>
PUSH_RELAY_SECRET=<el mismo valor que PUSH_SECRET>
```

y reiniciar: `sudo systemctl restart hotelgo-taxi`. Sin `PUSH_RELAY_URL` Spring solo registra en el log lo que enviaría.

## Probarla a mano

```bash
curl -X POST "<URL de la función>" \
  -H "Content-Type: application/json" -H "X-Push-Secret: <secreto>" \
  -d '{"tokens":["<token FCM del celular>"],"title":"Prueba","body":"Hola desde Lambda","data":{"type":"PRUEBA"}}'
# → {"sent": 1, "failed": 0, "invalidTokens": []}
```

## Contrato

| Respuesta | Cuándo |
|---|---|
| `200 {"sent","failed","invalidTokens"}` | Se intentó el envío. `invalidTokens` son los tokens que FCM marcó como no registrados (Spring los borra). |
| `400` | Falta `tokens` o `title`, JSON inválido o más de 500 tokens. |
| `401` | Cabecera `X-Push-Secret` ausente o incorrecta. |
| `502` | Credencial de Firebase ausente o FCM no disponible (Spring lo registra y sigue). |
