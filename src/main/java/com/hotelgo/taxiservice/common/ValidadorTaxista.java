package com.hotelgo.taxiservice.common;

import com.hotelgo.taxiservice.taxista.TipoDocumento;

import java.time.LocalDate;
import java.time.Period;
import java.util.regex.Pattern;

/**
 * Reglas de validación de los datos de un taxista, compartidas por el autoregistro, la edición del perfil
 * y la edición hecha por el Superadmin. Las mismas reglas están en {@code static/js/validaciones.js}
 * para avisar en el formulario antes de enviar; el servidor es quien manda.
 */
public final class ValidadorTaxista {

    private ValidadorTaxista() {
    }

    /** Letras (con tildes y ñ), espacios, apóstrofo y guion; entre 2 y 60 caracteres. */
    public static final String REGEX_NOMBRE = "^\\p{L}[\\p{L} '\\-]{1,59}$";
    /** Correo con dominio y extensión (ej. nombre@dominio.com). */
    public static final String REGEX_CORREO = "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(\\.[A-Za-z0-9\\-]+)*\\.[A-Za-z]{2,}$";
    /** Teléfono: +opcional, dígitos y espacios (se cuentan los dígitos aparte: 9 a 15). */
    public static final String REGEX_TELEFONO = "^\\+?[0-9 ]{9,20}$";
    /** Placa peruana: 3 caracteres, guion, 3 caracteres (ej. ABC-123, V2C-452). */
    public static final String REGEX_PLACA = "^[A-Za-z0-9]{3}-[A-Za-z0-9]{3}$";
    /** Marca y modelo (opcionales, vacío permitido): letras, números, espacios, guion y punto. */
    public static final String REGEX_MARCA_MODELO = "^(?:[\\p{L}0-9][\\p{L}0-9 .\\-]{0,59})?$";
    /** Color (opcional, vacío permitido): solo letras, espacios y guion. */
    public static final String REGEX_COLOR = "^(?:\\p{L}[\\p{L} \\-]{1,39})?$";
    /** Contraseña: mínimo 8 caracteres con al menos una letra y un número. */
    public static final String REGEX_PASSWORD = "^(?=.*[A-Za-z])(?=.*[0-9]).{8,72}$";

    public static final int EDAD_MINIMA = 18;
    public static final int EDAD_MAXIMA = 90;

    private static final Pattern DNI = Pattern.compile("^[0-9]{8}$");
    private static final Pattern CARNET_EXTRANJERIA = Pattern.compile("^[A-Za-z0-9]{9,12}$");
    private static final Pattern PASAPORTE = Pattern.compile("^[A-Za-z0-9]{6,12}$");
    private static final Pattern PASSWORD = Pattern.compile(REGEX_PASSWORD);

    /** El formato del número depende del tipo: DNI 8 dígitos, carnet de extranjería 9-12, pasaporte 6-12. */
    public static void validarDocumento(TipoDocumento tipo, String numero) {
        if (tipo == null || numero == null) {
            throw new IllegalArgumentException("Indica el tipo y el número de documento");
        }
        String n = numero.trim();
        switch (tipo) {
            case DNI -> {
                if (!DNI.matcher(n).matches()) {
                    throw new IllegalArgumentException("El DNI debe tener exactamente 8 dígitos");
                }
            }
            case CARNET_EXTRANJERIA -> {
                if (!CARNET_EXTRANJERIA.matcher(n).matches()) {
                    throw new IllegalArgumentException(
                            "El carnet de extranjería debe tener entre 9 y 12 letras o números");
                }
            }
            case PASAPORTE -> {
                if (!PASAPORTE.matcher(n).matches()) {
                    throw new IllegalArgumentException("El pasaporte debe tener entre 6 y 12 letras o números");
                }
            }
        }
    }

    /** Mayor de 18 años y fecha razonable (no futura, no más de 90 años). */
    public static void validarFechaNacimiento(LocalDate fecha) {
        if (fecha == null) {
            throw new IllegalArgumentException("Indica la fecha de nacimiento");
        }
        LocalDate hoy = ZonaHoraria.hoyEnLima();
        if (!fecha.isBefore(hoy)) {
            throw new IllegalArgumentException("La fecha de nacimiento debe ser anterior a hoy");
        }
        int edad = Period.between(fecha, hoy).getYears();
        if (edad < EDAD_MINIMA) {
            throw new IllegalArgumentException("El conductor debe ser mayor de " + EDAD_MINIMA + " años");
        }
        if (edad > EDAD_MAXIMA) {
            throw new IllegalArgumentException("La fecha de nacimiento no es válida (más de " + EDAD_MAXIMA + " años)");
        }
    }

    /** Entre 9 y 15 dígitos en total (con o sin +código de país). */
    public static void validarTelefono(String telefono) {
        if (telefono == null || !telefono.trim().matches(REGEX_TELEFONO)) {
            throw new IllegalArgumentException("El teléfono solo puede tener números, espacios y un + inicial");
        }
        long digitos = telefono.chars().filter(Character::isDigit).count();
        if (digitos < 9 || digitos > 15) {
            throw new IllegalArgumentException("El teléfono debe tener entre 9 y 15 dígitos");
        }
    }

    public static void validarPassword(String password) {
        if (password == null || !PASSWORD.matcher(password).matches()) {
            throw new IllegalArgumentException(
                    "La contraseña debe tener al menos 8 caracteres, con al menos una letra y un número");
        }
    }

    /** Valida lo que no se puede expresar con una anotación (depende de otros campos o de la fecha de hoy). */
    public static void validarDatos(TipoDocumento tipo, String numeroDocumento, LocalDate fechaNacimiento,
                                    String telefono) {
        validarDocumento(tipo, numeroDocumento);
        validarFechaNacimiento(fechaNacimiento);
        validarTelefono(telefono);
    }
}
