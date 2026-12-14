# -*- coding: utf-8 -*-
"""Genera docs/usuarios-y-roles-demo.xlsx (usuarios, roles, hoteles y cómo entrar). Sin contraseñas."""
import sys
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.utils import get_column_letter
import gen_demo
from catalogo_hoteles import H

SALIDA = sys.argv[1] if len(sys.argv) > 1 else "usuarios-y-roles-demo.xlsx"
DORADO = PatternFill("solid", fgColor="B8862B"); CLARO = PatternFill("solid", fgColor="F6EFE0")
borde = Border(*(Side(style="thin", color="D9CBB0"),) * 4)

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

wb = Workbook()
# Usuarios con acceso (cuentas de prueba reales). Contraseñas: no se guardan aqui.
USU = [
 ("Juan Pérez", "Cliente", "App móvil", "hg2cli7kx9@yopmail.com", "Juan Pérez / juan", "—", "Cliente principal de la demo: reservas HG-GM7LJM (taxi), historial y tarjeta Visa 4242", "Firebase Auth"),
 ("María López", "Administrador de hotel", "App móvil", "hg2adm4qm8@yopmail.com", "María López / maria", "Máncora Beach House (id 5)", "Confirma reservas, check-in/out, cobros, servicios, cuartos y estadísticas", "Firebase Auth"),
 ("Carlos García (TST-001)", "Taxista", "App móvil y web", "hg2tax6zp3@yopmail.com", "Carlos García / carlos", "—", "Taxista de la prueba de punta a punta (placa TST-001)", "Firebase Auth + web de taxistas"),
 ("Cuenta superadmin de la app", "Superadministrador", "App móvil", "(correo de la cuenta con rol superadmin en Firestore: confirmar)", "—", "Todos", "Hoteles, usuarios, logs y resumen del sistema", "Firebase Auth"),
 ("Super Administrador", "Superadministrador web", "Web de taxistas", "superadmin@hotelgo.com", "—", "Todos", "Aprobaciones, conductores, servicios de taxi, configuración", "Web de taxistas (MySQL)"),
 ("Mario Alberto Rojas Prueba", "Taxista", "Web de taxistas", "hg2tax9demo@yopmail.com", "—", "—", "Conductor creado el 14/12/2026 para documentar aprobación; placa XYZ-789", "Web de taxistas (MySQL)"),
 ("Carlos García (ABC-123)", "Taxista", "Web de taxistas", "hg2tax3wn5@yopmail.com", "—", "—", "Segundo conductor del mismo nombre, placa ABC-123 (no confundir con TST-001)", "Web de taxistas (MySQL)"),
 ("Kent Jianbin Lin Chan", "Taxista", "Web de taxistas", "hotelgoofficial@gmail.com", "—", "—", "Conductor real del equipo, placa ADD-WT3", "Web de taxistas (MySQL)"),
 ("Ricardo Huamán Condori", "Taxista (datos de ejemplo)", "Web de taxistas", "ricardo.huaman@demo.hotelgo.invalid", "—", "—", "Sin acceso real: correo de ejemplo, placa C3A-482", "Web de taxistas (MySQL)"),
 ("Luz Mery Quispe Flores", "Taxista (datos de ejemplo)", "Web de taxistas", "luz.quispe@demo.hotelgo.invalid", "—", "—", "Sin acceso real, placa D7K-915", "Web de taxistas (MySQL)"),
 ("Julio Cáceres Vargas", "Taxista (datos de ejemplo)", "Web de taxistas", "julio.caceres@demo.hotelgo.invalid", "—", "—", "Sin acceso real, placa B2M-370", "Web de taxistas (MySQL)"),
]
hoja(wb, "Usuarios y roles", ["Nombre", "Rol", "Dónde entra", "Correo", "Nombre de usuario (login)", "Hotel", "Qué hace en la demo", "Sistema", "Contraseña"],
     [list(u) + ["(la tiene el equipo; no se guarda aquí)"] for u in USU], [28, 24, 18, 36, 24, 26, 52, 28, 30], primera=True)

# Hoteles
filas = []
for hid, nom, ciu in [(1, "Kuntur Wasi Boutique", "Cusco"), (2, "Casa Andina", "Lima"), (4, "Tierra Viva", "Piura"), (5, "Máncora Beach House", "Máncora, Piura"),
                      (7, "Resort Lago Titicaca", "Puno"), (8, "Hotel Paracas", "Paracas, Ica"), (11, "Palacio Inka Cusco", "Cusco"), (12, "Mirador de los Apus", "Valle Sagrado, Cusco")]:
    filas.append([hid, nom, ciu, "Existente", "6 a 8 cuartos; se agregan Económica, Deluxe Vista y Lux" if hid in gen_demo.EXISTENTES else "Los que ya tenía", "María López" if hid == 5 else "—"])
for h in H:
    filas.append([h["id"], h["nombre"], "%s, %s" % (h["ciudad"], h["depto"]), "Nuevo (demo-v2)", "12 cuartos: 3 Estándar, 2 Económica, 3 Doble Superior, 2 Deluxe Vista, 1 Suite, 1 Lux", "—"])
hoja(wb, "Hoteles", ["Id", "Hotel", "Ciudad, departamento", "Origen", "Cuartos", "Administrador con acceso"], filas, [6, 36, 30, 18, 60, 24])

# Clientes ficticios
filas = [["demo_cli_%02d" % (i + 1), n, "+51 900 100 %03d" % (i + 1), "Solo aparece como huésped en reservas y reseñas del historial; no tiene cuenta para entrar"] for i, n in enumerate(gen_demo.NOMBRES)]
hoja(wb, "Clientes del historial", ["Id interno", "Nombre", "Teléfono de ejemplo", "Nota"], filas, [14, 28, 20, 80])

# Cómo entrar
filas = [["Correo", "Escribe el correo completo y la contraseña de la cuenta"], ["Nombre de usuario (solo app móvil)", "Escribe «Juan Pérez», «María López» o «Carlos García» (también sin tildes o solo el nombre) y la contraseña. Aplica a las 3 cuentas de prueba de la app"],
         ["Web de taxistas", "Entra con el correo en /login-admin; el nombre de usuario no aplica ahí"], ["Contraseñas", "No se guardan en este archivo; las tiene el equipo"]]
hoja(wb, "Cómo entrar", ["Forma", "Detalle"], filas, [34, 110])
wb.save(SALIDA)
print("guardado", SALIDA)
