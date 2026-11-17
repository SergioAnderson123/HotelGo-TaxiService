"""
Empaqueta la Lambda en dist/notificar-fcm.zip listo para subir a la consola de AWS.
Uso (desde esta carpeta):   python build.py

Instala las dependencias para el runtime de Lambda (Linux x86_64, Python 3.12), aunque corras esto en Windows.
Solo hacen falta google-auth y requests (puro Python casi todo); boto3 ya viene en el runtime.
"""
import os
import shutil
import subprocess
import sys
import zipfile

AQUI = os.path.dirname(os.path.abspath(__file__))
BUILD = os.path.join(AQUI, "build")
DIST = os.path.join(AQUI, "dist")
ZIP = os.path.join(DIST, "notificar-fcm.zip")


def main():
    shutil.rmtree(BUILD, ignore_errors=True)
    os.makedirs(BUILD)
    os.makedirs(DIST, exist_ok=True)

    subprocess.check_call([
        sys.executable, "-m", "pip", "install", "-r", os.path.join(AQUI, "requirements.txt"),
        "--target", BUILD,
        "--platform", "manylinux2014_x86_64",
        "--implementation", "cp",
        "--python-version", "3.12",
        "--only-binary=:all:",
        "--upgrade", "--no-compile", "--quiet",
    ])
    shutil.copy(os.path.join(AQUI, "lambda_function.py"), BUILD)

    with zipfile.ZipFile(ZIP, "w", zipfile.ZIP_DEFLATED) as z:
        for carpeta, _, archivos in os.walk(BUILD):
            for nombre in archivos:
                ruta = os.path.join(carpeta, nombre)
                z.write(ruta, os.path.relpath(ruta, BUILD))
    shutil.rmtree(BUILD, ignore_errors=True)
    print("Listo: %s (%.1f MB)" % (ZIP, os.path.getsize(ZIP) / 1024 / 1024))


if __name__ == "__main__":
    main()
