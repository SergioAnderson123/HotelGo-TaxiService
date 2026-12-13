package com.hotelgo.taxiservice.common;

import com.hotelgo.taxiservice.taxista.TipoDocumento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class ValidadorTaxistaTest {

    private static boolean coincide(String regex, String valor) {
        return Pattern.compile(regex).matcher(valor).matches();
    }

    // ── Documento ──

    @Test
    void dni_debeTenerOchoDigitos() {
        assertDoesNotThrow(() -> ValidadorTaxista.validarDocumento(TipoDocumento.DNI, "72845190"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarDocumento(TipoDocumento.DNI, "1234567"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarDocumento(TipoDocumento.DNI, "123456789"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarDocumento(TipoDocumento.DNI, "7284519A"));
    }

    @Test
    void carnetYPasaporte_aceptanLetrasYNumerosEnSuLargo() {
        assertDoesNotThrow(() -> ValidadorTaxista.validarDocumento(TipoDocumento.CARNET_EXTRANJERIA, "001234567"));
        assertThrows(IllegalArgumentException.class,
                () -> ValidadorTaxista.validarDocumento(TipoDocumento.CARNET_EXTRANJERIA, "12345"));
        assertDoesNotThrow(() -> ValidadorTaxista.validarDocumento(TipoDocumento.PASAPORTE, "AB123456"));
        assertThrows(IllegalArgumentException.class,
                () -> ValidadorTaxista.validarDocumento(TipoDocumento.PASAPORTE, "AB 123"));
    }

    // ── Fecha de nacimiento ──

    @Test
    void fechaNacimiento_exigeMayorDeEdadYFechaRazonable() {
        LocalDate hoy = ZonaHoraria.hoyEnLima();
        assertDoesNotThrow(() -> ValidadorTaxista.validarFechaNacimiento(hoy.minusYears(30)));
        assertDoesNotThrow(() -> ValidadorTaxista.validarFechaNacimiento(hoy.minusYears(18)));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarFechaNacimiento(hoy.minusYears(18).plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarFechaNacimiento(hoy.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarFechaNacimiento(hoy.minusYears(120)));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarFechaNacimiento(null));
    }

    // ── Teléfono ──

    @ParameterizedTest
    @ValueSource(strings = {"987654321", "+51 987 654 321", "+51987654321", "+1 415 555 2671"})
    void telefono_validos(String tel) {
        assertDoesNotThrow(() -> ValidadorTaxista.validarTelefono(tel));
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "abc987654321", "98765432", "+51 98765-4321", "9876543210123456", ""})
    void telefono_invalidos(String tel) {
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarTelefono(tel));
    }

    // ── Expresiones regulares usadas en las anotaciones ──

    @ParameterizedTest
    @ValueSource(strings = {"Carlos Alberto", "María José", "O'Brien", "Quispe-Mamani", "Ñusta"})
    void nombre_valido(String v) {
        assertTrue(coincide(ValidadorTaxista.REGEX_NOMBRE, v), v);
    }

    @ParameterizedTest
    @ValueSource(strings = {"A", "Carlos123", "Carlos@", " Carlos", "", "<script>"})
    void nombre_invalido(String v) {
        assertFalse(coincide(ValidadorTaxista.REGEX_NOMBRE, v), v);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABC-123", "V2C-452", "t4x-101"})
    void placa_valida(String v) {
        assertTrue(coincide(ValidadorTaxista.REGEX_PLACA, v), v);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABC123", "AB-1234", "ABCD-12", "ABC 123", "AB#-123", ""})
    void placa_invalida(String v) {
        assertFalse(coincide(ValidadorTaxista.REGEX_PLACA, v), v);
    }

    @ParameterizedTest
    @ValueSource(strings = {"carlos@gmail.com", "a.b-c+d@mail.hotelgo.com.pe"})
    void correo_valido(String v) {
        assertTrue(coincide(ValidadorTaxista.REGEX_CORREO, v), v);
    }

    @ParameterizedTest
    @ValueSource(strings = {"carlos", "carlos@", "carlos@dominio", "@dominio.com", "car los@dominio.com", "carlos@dominio.c"})
    void correo_invalido(String v) {
        assertFalse(coincide(ValidadorTaxista.REGEX_CORREO, v), v);
    }

    @Test
    void marcaModeloColor_sonOpcionalesPeroSiHayDebenSerValidos() {
        assertTrue(coincide(ValidadorTaxista.REGEX_MARCA_MODELO, ""));
        assertTrue(coincide(ValidadorTaxista.REGEX_MARCA_MODELO, "Corolla XLi 1.8"));
        assertFalse(coincide(ValidadorTaxista.REGEX_MARCA_MODELO, "<b>x</b>"));
        assertTrue(coincide(ValidadorTaxista.REGEX_COLOR, ""));
        assertTrue(coincide(ValidadorTaxista.REGEX_COLOR, "Blanco perla"));
        assertFalse(coincide(ValidadorTaxista.REGEX_COLOR, "Blanco123"));
    }

    // ── Contraseña ──

    @Test
    void password_minimoOchoConLetraYNumero() {
        assertDoesNotThrow(() -> ValidadorTaxista.validarPassword("Taxista123"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarPassword("abc123"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarPassword("sololetras"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarPassword("12345678"));
        assertThrows(IllegalArgumentException.class, () -> ValidadorTaxista.validarPassword(null));
    }
}
