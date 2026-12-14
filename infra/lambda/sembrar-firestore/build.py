"""
Empaqueta la Lambda en dist/sembrar-firestore.zip. Uso (desde esta carpeta):   python build.py [ruta/al/repo/HotelGo]

Copia al paquete las fotos de hoteles y habitaciones que ya trae la app (app/src/main/res/drawable-nodpi/hotel_*.jpg
y room_*.jpg) para publicarlas en S3. Por defecto busca el repo de la app en ../../../../HotelGo.
"""
import glob
import os
import shutil
import subprocess
import sys
import zipfile

AQUI = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(AQUI, "build")
DIST = os.path.join(AQUI, "dist")
ZIP = os.path.join(DIST, "sembrar-firestore.zip")


def main():
    app = sys.argv[1] if len(sys.argv) > 1 else os.path.abspath(os.path.join(AQUI, "..", "..", "..", "..", "HotelGo"))
    origen = os.path.join(app, "app", "src", "main", "res", "drawable-nodpi")
    fotos = glob.glob(os.path.join(origen, "hotel_*.jpg")) + glob.glob(os.path.join(origen, "room_*.jpg"))
    if not fotos:
        sys.exit("No encontre fotos en %s (pasa la ruta del repo HotelGo como argumento)" % origen)

    shutil.rmtree(BUILD, ignore_errors=True)
    os.makedirs(os.path.join(BUILD, "imagenes"))
    os.makedirs(DIST, exist_ok=True)
    subprocess.check_call([
        sys.executable, "-m", "pip", "install", "-r", os.path.join(AQUI, "requirements.txt"), "--target", BUILD,
        "--platform", "manylinux2014_x86_64", "--implementation", "cp", "--python-version", "3.12",
        "--only-binary=:all:", "--upgrade", "--no-compile", "--quiet"])
    shutil.copy(os.path.join(AQUI, "lambda_function.py"), BUILD)
    shutil.copy(os.path.join(AQUI, "seed.json"), BUILD)
    for f in fotos:
        shutil.copy(f, os.path.join(BUILD, "imagenes"))
    # fotos del catalogo de demostracion (hoteles nuevos y tipos de cuarto) que no estan en la app: ver imagenes_extra/CREDITOS.md
    extra = glob.glob(os.path.join(AQUI, "imagenes_extra", "*.jpg"))
    for f in extra:
        shutil.copy(f, os.path.join(BUILD, "imagenes"))
    fotos = fotos + extra
    # copia local para las pruebas
    shutil.rmtree(os.path.join(AQUI, "imagenes"), ignore_errors=True)
    shutil.copytree(os.path.join(BUILD, "imagenes"), os.path.join(AQUI, "imagenes"))

    with zipfile.ZipFile(ZIP, "w", zipfile.ZIP_DEFLATED) as z:
        for carpeta, _, archivos in os.walk(BUILD):
            for nombre in archivos:
                ruta = os.path.join(carpeta, nombre)
                z.write(ruta, os.path.relpath(ruta, BUILD))
    shutil.rmtree(BUILD, ignore_errors=True)
    print("Listo: %s (%.1f MB, %d fotos)" % (ZIP, os.path.getsize(ZIP) / 1024 / 1024, len(fotos)))


if __name__ == "__main__":
    main()
