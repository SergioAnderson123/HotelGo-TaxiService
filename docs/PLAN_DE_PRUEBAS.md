# HotelGo — Plan de pruebas

Recorrido para probar todo el sistema de punta a punta: **panel web de gestión de taxistas + API + app Android HotelGo**.
Cada fila dice **qué haces** y **qué debe pasar**. Marca el resultado y anota lo que no coincida.

> Cómo usarlo: ve en orden (las secciones B–H dependen de que la A pase). En la columna **R** pon ✅ (pasó), ❌ (falló) o ⚠️ (pasó
> con detalle). Si algo falla, anota el ID (ej. `P-23`), qué viste y una captura; con eso se corrige rápido.
> Para levantar el sistema ver [`GUIA_DESPLIEGUE_Y_ESTADO.md`](GUIA_DESPLIEGUE_Y_ESTADO.md). Contrato de la API: [`API.md`](../API.md).

## Índice

[0. Preparación](#0-preparación) · [A. Humo de infraestructura](#a-humo-de-infraestructura) · [B. Web pública](#b-web-pública) ·
[C. Registro de taxista](#c-registro-de-taxista-web) · [D. Panel del superadmin](#d-panel-web-del-superadmin) ·
[E. Portal del taxista (web)](#e-portal-web-del-taxista) · [F. App: huésped](#f-app-huésped) · [G. App: taxista](#g-app-taxista) ·
[H. App: admin de hotel y superadmin](#h-app-admin-de-hotel-y-superadmin) · [I. Flujo completo](#i-flujo-completo-de-punta-a-punta) ·
[J. Notificaciones push](#j-notificaciones-push) · [K. Fotos](#k-fotos-de-los-taxistas-s3) · [L. Seguridad](#l-seguridad-y-permisos) ·
[M. Resiliencia](#m-resiliencia-y-errores) · [N. Humo después de cada despliegue](#n-humo-después-de-cada-despliegue) · [Resumen](#resumen-de-resultados)

---

## 0. Preparación

**Entorno:** nube (`https://amqhepkll7.execute-api.us-east-1.amazonaws.com`) **o** local (`http://localhost:8080`). Anota cuál usas: `________`.
Learner Lab iniciado (si es nube) y la EC2 **en ejecución desde hace ≥ 3 min**.

**Cuentas que necesitas** (créalas antes; si ya existen, úsalas):

| Código | Rol | Cómo conseguirla |
|---|---|---|
| **SA** | Superadmin web | La del panel (en local: `superadmin@hotelgo.com` / `Admin123!` con el seed) |
| **T1** | Taxista **HABILITADO** | Regístrala en la web (sección C) y apruébala con SA |
| **T2** | Taxista **PENDIENTE** | Regístrala en la web y **no** la apruebes |
| **H1** | Huésped | Cuenta Google o correo **verificado** en la app (elige "Soy huésped") |
| **H2** | Otro huésped | Otra cuenta distinta (para pruebas de permisos) |
| **AH** | Admin de hotel | Hotel creado con `POST /api/hoteles` con el correo del admin, o usuario `ADMIN_HOTEL` en la base; entra con ese correo verificado |

**Dispositivos:** 1 navegador (idealmente 2 perfiles: uno para SA y otro para T1) y 1–2 emuladores/celulares con la app instalada
(si solo tienes uno, alterna entre huésped y taxista cerrando sesión; para el push necesitas que la app esté **en segundo plano**).
Android 13+: acepta el permiso de notificaciones cuando lo pida.

**Herramientas:** `curl` (Git Bash) para las pruebas de API sin sesión.

**Estados del viaje** (para entender los resultados):

```
SOLICITADO ──(taxista acepta)──► ASIGNADO ──► EN_CAMINO ──► EN_TRASLADO ──(QR correcto)──► FINALIZADO
    │                                │
    └──────────(huésped cancela / nadie acepta en 30 min)──────────► CANCELADO      (EN_CAMINO y EN_TRASLADO ya no se pueden cancelar)
```

---

## A. Humo de infraestructura

Cambia `G` por la URL de tu entorno.

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-01 | `curl -s -o /dev/null -w "%{http_code}" $G/` | `200` (landing). Si da `503`: la EC2 sigue arrancando (espera 2–3 min) | ☐ |
| P-02 | `curl … $G/login-admin` y `$G/registro-taxista` | `200` ambas | ☐ |
| P-03 | `curl … $G/css/hotelgo.css` y `$G/js/app.js` | `200` (estáticos) | ☐ |
| P-04 | `curl … $G/dashboard` (sin sesión) | `401` con `curl`; en el navegador debe llevarte al login (`/login-admin`) | ☐ |
| P-05 | `curl … $G/api/viajes`, `/api/taxistas/disponibles`, `/api/configuracion`, `/api/hoteles` | `401` en todas (la API exige sesión/token) | ☐ |
| P-06 | `curl … $G/api/fotos/presign -X POST -H "Content-Type: application/json" -d '{}'` y `$G/api/dispositivos -X POST …` | `401` | ☐ |
| P-07 | `curl -X POST <URL Lambda push> -d '{}'` | `401` (sin secreto) | ☐ |
| P-08 | `curl -X POST <URL Lambda fotos> -d '{}'` | `401` | ☐ |
| P-09 | Abre la URL del entorno en el navegador | Se ve la landing, **con candado HTTPS** (nube) y sin errores en la consola del navegador | ☐ |
| P-10 | Entra por SSH y `sudo systemctl status hotelgo-taxi` | `active (running)`; `journalctl` sin `ERROR` recientes | ☐ |

---

## B. Web pública

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-11 | Abre `/` | Landing de HotelGo con opciones **Iniciar sesión** y **Registrarse como taxista** | ☐ |
| P-12 | Clic en **Iniciar sesión** | Va a `/login-admin` con formulario de correo y contraseña | ☐ |
| P-13 | Clic en **Registrarse como taxista** | Va a `/registro-taxista` (formulario por pasos: datos personales, vehículo, fotos) | ☐ |
| P-14 | En el login, escribe una clave **incorrecta** | Vuelve al login con mensaje de error; no entra | ☐ |
| P-15 | Repite el login incorrecto **11 veces seguidas** (mismo minuto) | A partir del intento 11 responde **429** "Demasiadas solicitudes. Intenta de nuevo en N segundos". Pasado el tiempo, vuelve a permitir | ☐ |
| P-16 | `/logout` estando fuera de sesión | Redirige a la landing sin error | ☐ |

---

## C. Registro de taxista (web)

Abre `/registro-taxista`. Datos de prueba válidos: DNI de 8 dígitos, placa tipo `ABC-123`, contraseña ≥ 6.

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-17 | Envía el formulario **vacío** | No envía; marca los campos obligatorios | ☐ |
| P-18 | Contraseña de 4 caracteres | "La contraseña debe tener al menos 6 caracteres." | ☐ |
| P-19 | Contraseña y confirmación **distintas** | "Las contraseñas no coinciden…" | ☐ |
| P-20 | Registro completo y válido (T2) **con** fotos de perfil y de vehículo | Mensaje de éxito: el expediente fue recibido y el **superadmin lo evaluará**. Estado **PENDIENTE** | ☐ |
| P-21 | En Firebase → Authentication → Usuarios | Existe el usuario con ese correo (cuenta creada al registrarse) | ☐ |
| P-22 | Registra otra vez con el **mismo DNI** | Rechaza: "Ya existe un taxista registrado con ese número de documento" y **no queda** una cuenta nueva en Firebase (se revierte) | ☐ |
| P-23 | Registra con la **misma placa** | "Ya existe un taxista registrado con esa placa" | ☐ |
| P-24 | Registra con el **mismo correo** | Rechaza (Firebase: "Ya existe una cuenta… con ese correo" o el backend: correo duplicado) | ☐ |
| P-25 | Sube una foto grande (varios MB) | Se reduce en el navegador y se sube sin error (ver sección K para el destino) | ☐ |
| P-26 | Registra **sin** fotos | Permitido (las fotos son opcionales) | ☐ |
| P-27 | Intenta iniciar sesión **como T2 (PENDIENTE)** en `/login-admin` | Puede entrar a su portal, pero ve el estado **PENDIENTE**; en la app **no** puede operar como taxista (ver G) | ☐ |

---

## D. Panel web del superadmin

Inicia sesión como **SA** en `/login-admin`.

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-28 | Login correcto como SA | Redirige a `/dashboard` (Panel general) | ☐ |
| P-29 | Mira el **Panel general** | 4 indicadores cargan (sin quedarse en "Cargando…"): **Conductores**, **Viajes hoy**, **Solicitados** (sin asignar), **En curso** (asignados/en camino/en traslado) | ☐ |
| P-30 | Menú lateral | Entradas: Panel, Conductores, Aprobaciones, Viajes, Configuración; todas abren sin error | ☐ |
| P-31 | **Aprobaciones** | Lista a T2 (y otros PENDIENTES) con nombre, documento, vehículo | ☐ |
| P-32 | Abre la **evaluación** de T2 | Se ven sus datos y las **fotos** del conductor y del vehículo (o "Sin foto") | ☐ |
| P-33 | **Aprueba** a T2 (confirmar en el modal) | Pasa a **HABILITADO**; sale de Aprobaciones y aparece en Conductores. Si el correo está configurado, T2 recibe el **correo de aprobación** (nube hoy: no se envía, ver Guía §3.5) | ☐ |
| P-34 | Aprueba a otro y **recházalo/deshabilítalo** | Pasa a **DESHABILITADO**; no puede operar en la app | ☐ |
| P-35 | Intenta devolver a un taxista a PENDIENTE (API: `PATCH /api/taxistas/{id}/estado` con `PENDIENTE`) | Error 400 "Un taxista no puede volver al estado PENDIENTE" | ☐ |
| P-36 | **Conductores**: filtra por estado (habilitados/deshabilitados) | La tabla filtra bien | ☐ |
| P-37 | Conductores → **Nuevo conductor** (formulario) con datos válidos | Se crea; aparece en la lista | ☐ |
| P-38 | Edita un conductor (cambia teléfono y color del auto) | Se guarda; al recargar sigue igual | ☐ |
| P-39 | Edita usando una **placa o documento ya existentes** de otro | Rechaza con el mensaje de duplicado | ☐ |
| P-40 | **Viajes**: lista de servicios (luego de la sección I tendrá datos) | Muestra código de reserva, pasajero, hotel, estado, taxista; los botones de filtro por estado funcionan | ☐ |
| P-41 | **Configuración**: cambia tarifa base y guarda | Mensaje de guardado; al recargar el valor **persiste** | ☐ |
| P-42 | Configuración: valores inválidos (negativos / vacíos) | Los rechaza con mensaje claro y no guarda | ☐ |
| P-43 | **Perfil** | Muestra los datos del superadmin | ☐ |
| P-44 | **Cerrar sesión** | Vuelve a la landing; al presionar "atrás" y abrir `/dashboard` **no** entra | ☐ |
| P-45 | Con la sesión cerrada, abre `/dashboard`, `/aprobaciones`, `/conductores`, `/viajes`, `/configuracion` | Todas redirigen al login | ☐ |
| P-46 | Inicia sesión como **taxista** (T1) y abre `/dashboard` | **No** se permite (403/redirección): solo el superadmin | ☐ |

---

## E. Portal web del taxista

Inicia sesión como **T1** (HABILITADO) en `/login-admin`.

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-47 | Login correcto como T1 | Redirige a `/perfil-taxista` y muestra su estado **HABILITADO** | ☐ |
| P-48 | Mira su perfil | Datos personales, vehículo y fotos; **valoración promedio** si ya tiene calificaciones | ☐ |
| P-49 | Cambia teléfono y color del auto → guardar | Se guarda; al recargar persiste | ☐ |
| P-50 | Cambia la placa a la de otro taxista | Rechaza (placa duplicada) | ☐ |
| P-51 | Abre `/perfil-taxista` **sin sesión** | Redirige a `/login-admin` | ☐ |
| P-52 | Login como T2 (PENDIENTE) | Ve su estado **PENDIENTE** (en espera de aprobación) | ☐ |

---

## F. App: huésped

Instala la app. Inicia sesión como **H1**. Si es la primera vez en esa cuenta, la app pide **elegir rol** → "Soy huésped".

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-53 | Abre la app sin sesión | Splash → pantalla de **login** (Firebase: Google / correo) | ☐ |
| P-54 | Registro con correo nuevo | Envía correo de verificación y pide confirmarlo; hasta verificar no entra | ☐ |
| P-55 | Login con Google | Entra y, si es la 1.ª vez, ofrece elegir rol | ☐ |
| P-56 | Elige "Soy huésped" | Abre el panel del huésped (Inicio, reservas, perfil…); el rol queda guardado: al **cerrar y abrir** la app entra directo | ☐ |
| P-57 | Inicio → **buscar hotel** (destino/fechas) | Muestra resultados; abre el **detalle** de un hotel (fotos, servicios, reseñas) | ☐ |
| P-58 | Elige habitación y **confirma una reserva** | La reserva aparece en **Mis reservas** con su código (p. ej. `HG-xxxxx`) y estado correcto | ☐ |
| P-59 | Cierra la app por completo y ábrela | Las reservas **siguen ahí** (persistencia) | ☐ |
| P-60 | Perfil: **Métodos de pago**, **Direcciones guardadas**, **Preferencias de búsqueda** | Cada pantalla abre, permite agregar/editar y mantiene los datos | ☐ |
| P-61 | **Chat** de una reserva con el hotel | Se puede enviar un mensaje y queda en la conversación | ☐ |
| P-62 | Reserva en estado "hospedado" → **Checkout** | Muestra el resumen y ofrece solicitar el **taxi gratuito al aeropuerto** | ☐ |
| P-63 | **Pedir taxi**: elige aeropuerto y envía | Aparece la pantalla de **seguimiento** con estado "Buscando taxista…" (SOLICITADO) y el botón **Cancelar servicio** | ☐ |
| P-64 | En el panel web (SA) → **Viajes** | Aparece el servicio con estado **SOLICITADO**, tu código de reserva, pasajero y hotel | ☐ |
| P-65 | Intenta pedir **otro taxi con la misma reserva** | Rechaza: la reserva ya tiene un servicio de taxi en curso | ☐ |
| P-66 | **Cancela** el servicio mientras está SOLICITADO | Se cancela; el seguimiento termina; en la web el viaje pasa a **CANCELADO** | ☐ |
| P-67 | Pide un taxi de nuevo (flujo completo en la sección I) | Ver I | ☐ |
| P-68 | (Con un taxista asignado) intenta cancelar **después de EN_CAMINO** | Mensaje "El taxista ya salió a recogerte: ya no se puede cancelar" | ☐ |
| P-69 | Pantalla del **código QR** | Muestra el código `TX-XXXXXXXX` (8 caracteres, sin 0/O/1/I) para entregar al taxista | ☐ |
| P-70 | Al finalizar el viaje | Pide **calificar** al taxista (estrellas + comentario); enviar muestra confirmación | ☐ |
| P-71 | Intenta calificar **dos veces** el mismo viaje | Rechaza (ya calificado) | ☐ |
| P-72 | **Notificaciones** (campana) | Lista los avisos recibidos (taxista asignado, en camino, finalizado…) | ☐ |
| P-73 | Perfil → **Cerrar sesión** | Vuelve al login; la sesión se limpia (y este celular deja de recibir push de la cuenta) | ☐ |
| P-74 | Cuenta con correo **sin verificar** | No entra hasta verificarlo | ☐ |

---

## G. App: taxista

Primero deja listas **T1** (HABILITADO) y **T2** (PENDIENTE) con la sección C/D.

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-75 | Login en la app con la cuenta de **T2 (PENDIENTE)**, elegir "Soy taxista" | Mensaje de que su cuenta está **pendiente de aprobación**; **no** abre el panel | ☐ |
| P-76 | Login con una cuenta que **no** se registró en la web y elegir "Soy taxista" | Rechaza: no existe un taxista con ese correo/UID | ☐ |
| P-77 | Login con **T1 (HABILITADO)** | Abre el panel del taxista (Inicio, Historial, Perfil, Configuración) con su nombre y vehículo | ☐ |
| P-78 | Ponte **En línea** | El estado cambia a "En línea" y se recuerda si cierras y abres la app | ☐ |
| P-79 | Un huésped pide un taxi (P-63) | T1 recibe un aviso **"Nuevo servicio al aeropuerto"** (push, también con la app en segundo plano) y la solicitud aparece en el Inicio | ☐ |
| P-80 | **Acepta** la solicitud | El viaje queda **ASIGNADO** a T1; el huésped recibe "Taxista asignado" con nombre y placa | ☐ |
| P-81 | Dos taxistas aceptan la **misma** solicitud casi a la vez | Solo **uno** la obtiene; el otro ve "El pedido ya no está disponible…" | ☐ |
| P-82 | Con un viaje activo, intenta aceptar **otro** | Rechaza: "El taxista ya tiene un servicio en curso" | ☐ |
| P-83 | Pulsa **Voy en camino** | Estado **EN_CAMINO**; el huésped recibe "Tu taxista va en camino" y ve el mapa con la ubicación en vivo | ☐ |
| P-84 | Mientras conduce | La **ubicación** se reporta (~cada 5 s); el huésped ve moverse el auto y una **ETA** | ☐ |
| P-85 | Pulsa **Iniciar traslado** | Estado **EN_TRASLADO**; el huésped recibe "En ruta al aeropuerto" | ☐ |
| P-86 | **Finalizar** escaneando/escribiendo un QR **incorrecto** | Rechaza: "El código QR no corresponde a este servicio" | ☐ |
| P-87 | **Finalizar** con el QR correcto del huésped | Estado **FINALIZADO**; el huésped recibe "Llegaste a tu destino"; el viaje pasa al **Historial** del taxista con monto/fecha | ☐ |
| P-88 | **Historial** | Lista los viajes finalizados y las **ganancias** se calculan (gráfico/total) | ☐ |
| P-89 | **Calificaciones** (perfil) | Muestra la valoración y reseñas recibidas del huésped | ☐ |
| P-90 | El huésped **cancela** un viaje ya ASIGNADO a T1 | T1 recibe "Servicio cancelado" y queda libre para otro | ☐ |
| P-91 | **Configuración** → apaga "Notificaciones push" | Ya no muestra avisos (aunque lleguen); al prenderlo vuelve a mostrarlos | ☐ |
| P-92 | Pasa a **Desconectado** | Deja de ofrecerle solicitudes; el aviso pendiente se limpia | ☐ |
| P-93 | Desde el panel web (SA) **deshabilita** a T1 y T1 intenta aceptar/avanzar un viaje | La API responde 403 "El taxista no está habilitado para prestar servicios" | ☐ |
| P-94 | Taxista con **PENDIENTE/DESHABILITADO** pide la lista de solicitudes | 403 (no puede ver pedidos disponibles) | ☐ |
| P-95 | **Cerrar sesión** como taxista | Vuelve al login; este celular deja de recibir push de T1 | ☐ |

---

## H. App: admin de hotel y superadmin

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-96 | Login con el correo del **admin de hotel (AH)** | Abre el panel de **admin** (Dashboard, Reservas, Check-in, Cuartos, Mi hotel) | ☐ |
| P-97 | Admin: dashboard y reservas | Cargan con datos; al volver de otra pantalla se **actualizan** | ☐ |
| P-98 | Admin: **Check-in / Check-out** y cobro con **cobros adicionales** | El cobro registra el monto; el huésped recibe la notificación del cobro | ☐ |
| P-99 | Admin → **Mi hotel** (ubicación, lugares históricos, fotos mín. 4, servicios, políticas) | Cada pantalla permite editar y guarda | ☐ |
| P-100 | Admin → **Taxis del hotel** | Lista los servicios de taxi **de su hotel** (no de otros) | ☐ |
| P-101 | API como AH: `GET /api/viajes` | Solo ve los de **su hotel**; pedir `?hotelId=` de otro hotel → 403 | ☐ |
| P-102 | API como AH: aceptar / cambiar estado / finalizar un viaje | 403 (los administra el taxista) | ☐ |
| P-103 | API como AH: cancelar un viaje **de su hotel** / de otro hotel | De su hotel: OK; de otro: 403 | ☐ |
| P-104 | Login con el correo de **superadmin** (lista de la app) | Abre el panel de superadmin (hoteles, administradores, notificaciones) | ☐ |
| P-105 | Superadmin: **agregar hotel** y **crear un administrador** | Se crean; el nuevo admin puede entrar con su correo | ☐ |
| P-106 | Superadmin: **suspender** a un administrador y que intente entrar | Mensaje "Tu cuenta de administrador está suspendida…" y no entra | ☐ |
| P-107 | Superadmin: alertas al registrarse un hotel / cambiar el estado de un usuario | Aparece la notificación correspondiente | ☐ |

---

## I. Flujo completo de punta a punta

El caso principal del negocio. Usa **H1** (huésped, emulador A), **T1** (taxista, emulador B o el mismo alternando) y **SA** (navegador).

| Paso | Quién | Haz esto | Debe pasar | R |
|---|---|---|---|---|
| I-1 | SA | Revisa Aprobaciones y aprueba a T1 | T1 = HABILITADO | ☐ |
| I-2 | T1 | Login en la app → **En línea** | Panel listo; sin solicitudes | ☐ |
| I-3 | H1 | Reserva → checkout → **Pedir taxi** | H1 ve "Buscando taxista…" | ☐ |
| I-4 | SA | Panel → **Viajes** y Panel general | Viaje **SOLICITADO**; el contador "Solicitados" sube en 1 | ☐ |
| I-5 | T1 | (app en segundo plano) | Llega push "Nuevo servicio al aeropuerto" | ☐ |
| I-6 | T1 | Aceptar | Viaje **ASIGNADO**; SA ve el taxista asignado; "En curso" sube, "Solicitados" baja | ☐ |
| I-7 | H1 | (app en segundo plano) | Push "Taxista asignado: nombre, placa" | ☐ |
| I-8 | T1 | Voy en camino (y moverse/simular ubicación) | **EN_CAMINO**; H1 ve mapa y ETA; push "Tu taxista va en camino" | ☐ |
| I-9 | H1 | Intenta cancelar | Rechazado (409): ya salió | ☐ |
| I-10 | T1 | Iniciar traslado | **EN_TRASLADO**; push a H1 | ☐ |
| I-11 | H1 → T1 | H1 muestra el QR; T1 lo ingresa/escanea | **FINALIZADO**; T1 libre; viaje en su Historial | ☐ |
| I-12 | H1 | Recibe push "Llegaste a tu destino" y **califica** 5 estrellas | Confirmación; no se puede calificar otra vez | ☐ |
| I-13 | SA | **Conductores** / perfil de T1 | La **valoración promedio** de T1 refleja la calificación | ☐ |
| I-14 | SA | **Viajes** | El servicio figura **FINALIZADO** con fechas de solicitud, asignación y finalización | ☐ |
| I-15 | H1 | Pide otro taxi con **otra reserva** | Todo vuelve a funcionar (el estado anterior no estorba) | ☐ |

**Variante: cancelación con taxista asignado.** I-1…I-6, luego H1 cancela → T1 recibe "Servicio cancelado", viaje **CANCELADO**, T1 queda libre (P-90).
**Variante: nadie acepta.** H1 pide un taxi con **todos los taxistas desconectados** → pasados **30 min** el viaje pasa solo a **CANCELADO** y H1 recibe "No encontramos un taxista… Puedes volver a solicitarlo" (para probarlo rápido, en la EC2 pon `VIAJE_EXPIRA_MINUTOS=1`, reinicia y vuelve a `30` al terminar).

---

## J. Notificaciones push

La app debe estar **en segundo plano o cerrada** para el huésped (si está abierta, su pantalla de seguimiento ya avisa y no duplica). Taxista: recibe aunque esté abierta.

| ID | Evento | Quién recibe | Título esperado | R |
|---|---|---|---|---|
| P-108 | Se solicita un servicio | Todos los taxistas HABILITADOS con la app instalada | **Nuevo servicio al aeropuerto** (+ pasajero, hotel → aeropuerto) | ☐ |
| P-109 | Un taxista acepta | El huésped | **Taxista asignado** (nombre, placa) | ☐ |
| P-110 | Taxista en camino | El huésped | **Tu taxista va en camino** | ☐ |
| P-111 | Inicia el traslado | El huésped | **En ruta al aeropuerto** | ☐ |
| P-112 | Se finaliza | El huésped | **Llegaste a tu destino** | ☐ |
| P-113 | El huésped cancela (había taxista) | El taxista asignado | **Servicio cancelado** | ☐ |
| P-114 | Nadie acepta en 30 min | El huésped | **No encontramos un taxista** | ☐ |
| P-115 | Tocar la notificación | Abre la app en la pantalla correspondiente | — | ☐ |
| P-116 | Cierra sesión en el celular y provoca un evento de esa cuenta | **No** llega nada a ese celular | — | ☐ |
| P-117 | Desinstala la app, provoca un evento | No hay error en el servidor; el token muerto se limpia solo (la Lambda lo reporta y Spring lo borra) | — | ☐ |
| P-118 | Sin permiso de notificaciones (Android 13+) | La app no se cae; el aviso queda solo en la bandeja interna | — | ☐ |

---

## K. Fotos de los taxistas (S3)

Requiere la Lambda `procesar-foto`, el bucket y la **lectura pública de `pub/`** (Guía §3.9).

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-119 | Registra un taxista **con foto** (sección C) | El botón muestra "Subiendo fotografías…" y luego "Guardando expediente…" | ☐ |
| P-120 | En SA → evaluación del taxista | Las fotos se ven; la URL de la imagen es `https://hotelgo-fotos-….s3.us-east-1.amazonaws.com/pub/<uid>/<id>.jpg` (clic derecho → copiar dirección) | ☐ |
| P-121 | Abre esa URL en otra pestaña | Carga la imagen (≤ 1280 px). Con `_thumb.jpg` carga la miniatura (320 px) | ☐ |
| P-122 | Descarga la foto y revisa sus propiedades | **Sin metadatos EXIF/GPS** | ☐ |
| P-123 | Una foto tomada de lado (orientación EXIF) | Se ve **derecha** | ☐ |
| P-124 | En el servidor sin Lambda configurada (`FOTOS_RELAY_URL` vacío) | El registro **no falla**: la foto queda en base64 (respaldo) | ☐ |
| P-125 | Intenta subir un archivo que **no es imagen** (renombra un `.pdf` a `.jpg`) | No se publica; el taxista queda sin esa foto o el registro avisa; nada raro en el panel | ☐ |
| P-126 | `POST /api/fotos/presign` sin token | `401` | ☐ |
| P-127 | `PUT /api/taxistas/{id}` con `fotoUrl` = `javascript:alert(1)` o `http://…` | `400` "no es una foto válida" | ☐ |
| P-128 | (SA) `POST /api/fotos/migrar` | Devuelve `{migradas, fallidas, yaMigradas}`; las fotos antiguas en base64 pasan a URLs de S3; repetirlo no daña nada | ☐ |
| P-129 | En la app, abre la foto de un taxista con URL de S3 | Carga (la app ya soporta `https://`) | ☐ |

---

## L. Seguridad y permisos

Sin token (`curl`) y con distintas cuentas.

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-130 | Llama a cualquier `/api/**` **sin sesión** (excepto login, registro de taxista y consultas por uid/correo del propio flujo) | `401` | ☐ |
| P-131 | H2 pide `GET /api/viajes/{id}` de un viaje de H1 | `404` (no se revela que existe) | ☐ |
| P-132 | H2 intenta **cancelar** el viaje de H1 | `404` | ☐ |
| P-133 | Un huésped llama a `aceptar`, `estado`, `ubicacion` o `finalizar` | `403` | ☐ |
| P-134 | Un huésped pide `GET /api/viajes?taxistaId=…` | Solo ve **sus** viajes (ignora el filtro) | ☐ |
| P-135 | T1 pide `GET /api/viajes?taxistaId=<otro>` | `403` | ☐ |
| P-136 | T1 intenta **cancelar** o **calificar** | `403` | ☐ |
| P-137 | Un huésped califica a un taxista que **no** hizo su viaje | Rechazado | ☐ |
| P-138 | Token de Firebase **caducado / manipulado** | `401` (la app reintenta una vez y, si persiste, pide iniciar sesión) | ☐ |
| P-139 | Cuenta con correo **no verificado** intenta ser superadmin/taxista por correo | No obtiene ese rol (solo `CLIENTE`) | ☐ |
| P-140 | Solo SA: `PATCH /api/taxistas/{id}/estado`, `PUT /api/configuracion`, `POST /api/hoteles`, `POST /api/fotos/migrar` | Con otro rol → `403` | ☐ |
| P-141 | En campos del registro escribe `<script>alert(1)</script>` | Al verlo en el panel se muestra **como texto**, no se ejecuta | ☐ |
| P-142 | Cookie de sesión (nube) | Marcada **Secure** y **HttpOnly** (DevTools → Application → Cookies) | ☐ |
| P-143 | Llama a `http://<IP EC2>:8080/…` directo | Con `ORIGIN_VERIFY_SECRET` activo: `403 Acceso directo no permitido`. Sin activar: responde normal (⚠️ pendiente de la Guía §8) | ☐ |
| P-144 | 11+ intentos de login/registro en 1 minuto | `429` con `Retry-After` (P-15) | ☐ |
| P-145 | Revisa que el repositorio no contenga claves | `git grep -i "password\|secret"` solo muestra nombres de variables y claves de **desarrollo** del seed | ☐ |

---

## M. Resiliencia y errores

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| P-146 | En la app, **apaga el internet** y abre el seguimiento de un viaje | No se cae; reintenta en silencio y se recupera al volver la red | ☐ |
| P-147 | Apaga la EC2 (o corta el servicio) y usa la app | Mensaje de error entendible (no cierre inesperado); al volver el servicio todo se recupera | ☐ |
| P-148 | Reinicia el servicio (`systemctl restart hotelgo-taxi`) durante una sesión web | La sesión **sigue valiendo** (se guarda en MySQL) o pide iniciar sesión de nuevo, sin errores raros | ☐ |
| P-149 | Reinicia la EC2 entera | El servicio arranca solo en ~2–3 min; el gateway pasa de 503 a 200 | ☐ |
| P-150 | Pide un taxi y **reinicia el servicio** a mitad | El viaje y su estado persisten (están en MySQL) | ☐ |
| P-151 | La Lambda de push está caída (`PUSH_RELAY_URL` mal) | Los viajes **siguen funcionando**; solo no llegan avisos (el envío es asíncrono y nunca bloquea) | ☐ |
| P-152 | Cierra la app a mitad del flujo de checkout y reábrela | No se duplican servicios ni reservas | ☐ |
| P-153 | Envía JSON mal formado a la API | `400` con mensaje, nunca `500` con trazas | ☐ |

---

## N. Humo después de cada despliegue

Repite esto (5–10 min) cada vez que despliegues:

| ID | Haz esto | Debe pasar | R |
|---|---|---|---|
| S-1 | A-1 a A-10 (humo de infraestructura) | Todo como en la sección A | ☐ |
| S-2 | Login SA → Panel general | Los 4 indicadores cargan | ☐ |
| S-3 | `/registro-taxista` carga y valida campos | Sí | ☐ |
| S-4 | App: login → pedir taxi → cancelar | El viaje aparece y se cancela en el panel | ☐ |
| S-5 | Push: un evento real o `curl` a la Lambda con un token de prueba | `{"sent":1,…}` o `invalidTokens` (si es token falso) | ☐ |
| S-6 | `mvnw test` (con MySQL encendido) y `gradlew testDebugUnitTest` | Backend 118/118; app sin fallos | ☐ |

---

## Resumen de resultados

| Sección | Pruebas | ✅ | ❌ | ⚠️ | Observaciones |
|---|---|---|---|---|---|
| A. Infraestructura | 10 | | | | |
| B. Web pública | 6 | | | | |
| C. Registro de taxista | 11 | | | | |
| D. Panel del superadmin | 19 | | | | |
| E. Portal del taxista (web) | 6 | | | | |
| F. App huésped | 22 | | | | |
| G. App taxista | 21 | | | | |
| H. App admin y superadmin | 12 | | | | |
| I. Flujo completo | 15 + 2 variantes | | | | |
| J. Push | 11 | | | | |
| K. Fotos | 11 | | | | |
| L. Seguridad | 16 | | | | |
| M. Resiliencia | 8 | | | | |

**Para reportar un fallo:** ID de la prueba · entorno (nube/local) · cuenta usada · qué esperabas / qué pasó · captura de pantalla ·
hora aproximada (para buscar en `journalctl -u hotelgo-taxi`) y, si es de la app, `adb logcat -d | tail -100`.
