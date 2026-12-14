# -*- coding: utf-8 -*-
"""Genera el Excel de usuarios y roles de la demo a partir del volcado de Firestore (vivo.json). Sin contraseñas."""
import json, sys, collections
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter
import gen_demo

SALIDA = sys.argv[1] if len(sys.argv) > 1 else "usuarios-y-roles-demo.xlsx"
v = json.load(open("vivo.json", encoding="utf-8"))
DORADO = PatternFill("solid", fgColor="B8862B"); CLARO = PatternFill("solid", fgColor="F6EFE0")
borde = Border(*(Side(style="thin", color="D9CBB0"),) * 4)
ROL = {"cliente": "Cliente", "admin": "Administrador de hotel", "superadmin": "Superadministrador", "taxista": "Taxista"}


def hoja(wb, titulo, cab, filas, anchos, primera=False):
    ws = wb.active if primera else wb.create_sheet()
    ws.title = titulo
    ws.append(cab)
    for c in ws[1]:
        c.font = Font(bold=True, color="FFFFFF"); c.fill = DORADO; c.alignment = Alignment(vertical="center", wrap_text=True); c.border = borde
    for i, f in enumerate(filas):
        ws.append(f)
        for c in ws[ws.max_row]:
            c.alignment = Alignment(vertical="top", wrap_text=True); c.border = borde
            if i % 2: c.fill = CLARO
    for i, a in enumerate(anchos, 1): ws.column_dimensions[get_column_letter(i)].width = a
    ws.freeze_panes = "A2"; ws.auto_filter.ref = ws.dimensions
    return ws


hoteles = {int(h["id"]): h for h in v["hoteles"]}
admin_por_correo = {u.get("correo"): u for u in v["usuarios"] if u.get("correo")}
PRUEBA = {"hg2cli7kx9@yopmail.com": ("Juan Pérez / juan", "Cliente de la demo: reserva HG-GM7LJM (con taxi), historial y tarjeta Visa 4242"),
          "hg2adm4qm8@yopmail.com": ("María López / maria", "Administra Máncora Beach House: confirma reservas, check-in/out, cobros, servicios, cuartos y estadísticas"),
          "hg2tax6zp3@yopmail.com": ("Carlos García / carlos", "Taxista de la prueba de punta a punta (placa TST-001)"),
          "hg2tax3wn5@yopmail.com": ("—", "Segundo taxista llamado Carlos García (placa ABC-123); no confundir con TST-001")}
filas = []
for c in sorted(v["cuentas"], key=lambda c: (list(ROL).index(c.get("rol")) if c.get("rol") in ROL else 9, c.get("nombre") or "")):
    corre = c.get("correo", "")
    u = admin_por_correo.get(corre)
    hotel = ""
    if c.get("rol") == "admin" and u:
        hid = u.get("hotelAsignadoId")
        hotel = (hoteles.get(hid, {}).get("nombre") if hid else None) or u.get("hotelAsignado") or ""
        hotel = "%s (id %s)" % (hotel, hid) if hid else hotel
    alias, nota = PRUEBA.get(corre, ("—", "Cuenta del equipo" if corre.endswith(("@pucp.edu.pe", "@gmail.com")) else ""))
    filas.append([c.get("nombre") or "(sin nombre)", ROL.get(c.get("rol"), c.get("rol")), "App móvil" + (" y web de taxistas" if c.get("rol") == "taxista" else ""), corre, alias,
                  hotel or "—", "Sí" if c.get("activo") in (None, True) else "No (suspendida)", nota, "(la tiene el equipo; no se guarda aquí)"])
wb = Workbook()
hoja(wb, "Usuarios de la app", ["Nombre", "Rol", "Dónde entra", "Correo", "Nombre de usuario (login)", "Hotel asignado", "Activa", "Qué hace en la demo / nota", "Contraseña"],
     filas, [30, 24, 22, 38, 24, 34, 14, 60, 32], primera=True)

web = [("Super Administrador", "Superadministrador web", "superadmin@hotelgo.com", "Aprobaciones, conductores, servicios de taxi y configuración"),
       ("Mario Alberto Rojas Prueba", "Taxista", "hg2tax9demo@yopmail.com", "Conductor creado el 14/12/2026 para documentar la aprobación (placa XYZ-789)"),
       ("Carlos García", "Taxista", "hg2tax3wn5@yopmail.com", "Placa ABC-123"), ("Carlos García", "Taxista", "hg2tax6zp3@yopmail.com", "Placa TST-001, el de la prueba de punta a punta"),
       ("Kent Jianbin Lin Chan", "Taxista", "hotelgoofficial@gmail.com", "Placa ADD-WT3"),
       ("Ricardo Huamán Condori", "Taxista (ejemplo)", "ricardo.huaman@demo.hotelgo.invalid", "Datos de ejemplo sin acceso real, placa C3A-482"),
       ("Luz Mery Quispe Flores", "Taxista (ejemplo)", "luz.quispe@demo.hotelgo.invalid", "Datos de ejemplo sin acceso real, placa D7K-915"),
       ("Julio Cáceres Vargas", "Taxista (ejemplo)", "julio.caceres@demo.hotelgo.invalid", "Datos de ejemplo sin acceso real, placa B2M-370")]
hoja(wb, "Web de taxistas", ["Nombre", "Rol", "Correo", "Nota", "Contraseña"], [list(w) + ["(la tiene el equipo; no se guarda aquí)"] for w in web], [30, 26, 38, 70, 32])

res_por_hotel = collections.Counter(r["hotelId"] for r in v["reservas"])
hab_por_hotel = collections.Counter(h["hotelId"] for h in v["habitaciones"])
filas = []
for hid in sorted(hoteles):
    h = hoteles[hid]
    nuevo = h.get("semilla") == gen_demo.SEMILLA
    adm = [u.get("nombre") for u in v["usuarios"] if u.get("hotelAsignadoId") == hid]
    filas.append([hid, h.get("nombre"), h.get("ciudad"), "Nuevo (demo-v2)" if nuevo else "Existente", hab_por_hotel.get(hid, 0), res_por_hotel.get(hid, 0),
                  h.get("valoracion"), h.get("resenas"), ", ".join(a for a in adm if a) or "—"])
hoja(wb, "Hoteles", ["Id", "Hotel", "Ciudad", "Origen", "Cuartos (documentos)", "Reservas", "Valoración", "Reseñas", "Administradores asignados"], filas, [6, 38, 24, 16, 14, 12, 12, 10, 50])

asig = []
for u in sorted(v["usuarios"], key=lambda u: int(u["id"])):
    if "Admin" not in str(u.get("rol")): continue
    hid = u.get("hotelAsignadoId")
    h = hoteles.get(hid, {})
    asig.append([u.get("nombre"), u.get("correo"), hid, h.get("nombre"), h.get("ciudad"), "Sí" if u.get("activo") else "No",
                 "Cuenta de prueba / equipo" if str(u.get("correo", "")).endswith(("@email.com", "@pucp.edu.pe", "@gmail.com", "@yopmail.com")) else ""])
hoja(wb, "Asignaciones admin-hotel", ["Administrador", "Correo", "Id hotel", "Hotel asignado", "Ciudad", "Activo", "Nota"], asig, [32, 38, 10, 34, 20, 10, 30])
filas = [["demo_cli_%02d" % (i + 1), n, "+51 900 100 %03d" % (i + 1), "Solo aparece como huésped en reservas y reseñas del historial; no tiene cuenta para entrar"] for i, n in enumerate(gen_demo.NOMBRES)]
hoja(wb, "Clientes del historial", ["Id interno", "Nombre", "Teléfono de ejemplo", "Nota"], filas, [14, 28, 20, 80])
filas = [["Correo", "Escribe el correo completo y la contraseña de la cuenta"],
         ["Nombre de usuario (solo app móvil)", "Escribe «Juan Pérez», «María López» o «Carlos García» (también sin tildes o solo el nombre) y la contraseña. Aplica a las 3 cuentas de prueba de la app"],
         ["Web de taxistas", "Entra con el correo en /login-admin; el nombre de usuario no aplica ahí"], ["Contraseñas", "No se guardan en este archivo; las tiene el equipo"]]
hoja(wb, "Cómo entrar", ["Forma", "Detalle"], filas, [34, 110])
wb.save(SALIDA)
print("guardado", SALIDA, len(v["cuentas"]), "cuentas;", len(hoteles), "hoteles")
