package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.common.ValidadorTaxista;
import com.hotelgo.taxiservice.taxista.TipoDocumento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** Datos que el taxista completa al autoregistrarse desde la aplicación web. */
@Getter
@Setter
public class TaxistaRegistroRequest {

    /** UID único generado por Firebase Authentication al crear la cuenta. */
    @Size(max = 128, message = "El identificador de Firebase no es válido")
    private String firebaseUid;

    @NotBlank(message = "Los nombres son obligatorios")
    @Pattern(regexp = ValidadorTaxista.REGEX_NOMBRE,
            message = "Los nombres solo pueden tener letras, espacios, apóstrofo o guion (2 a 60 caracteres)")
    private String nombres;

    @NotBlank(message = "Los apellidos son obligatorios")
    @Pattern(regexp = ValidadorTaxista.REGEX_NOMBRE,
            message = "Los apellidos solo pueden tener letras, espacios, apóstrofo o guion (2 a 60 caracteres)")
    private String apellidos;

    @NotNull(message = "Selecciona el tipo de documento")
    private TipoDocumento tipoDocumento;

    @NotBlank(message = "El número de documento es obligatorio")
    @Size(max = 12, message = "El número de documento es demasiado largo")
    private String numeroDocumento;

    @NotNull(message = "La fecha de nacimiento es obligatoria")
    @Past(message = "La fecha de nacimiento debe ser anterior a hoy")
    private LocalDate fechaNacimiento;

    @NotBlank(message = "El correo electrónico es obligatorio")
    @Size(max = 150, message = "El correo electrónico es demasiado largo")
    @Pattern(regexp = ValidadorTaxista.REGEX_CORREO, message = "El correo electrónico no tiene un formato válido")
    private String correoElectronico;

    @Pattern(regexp = ValidadorTaxista.REGEX_PASSWORD,
            message = "La contraseña debe tener al menos 8 caracteres, con al menos una letra y un número")
    private String password;

    @NotBlank(message = "El teléfono es obligatorio")
    @Size(max = 20, message = "El teléfono es demasiado largo")
    @Pattern(regexp = ValidadorTaxista.REGEX_TELEFONO,
            message = "El teléfono solo puede tener números, espacios y un + inicial (9 a 15 dígitos)")
    private String telefono;

    @NotBlank(message = "El domicilio es obligatorio")
    @Size(min = 5, max = 200, message = "El domicilio debe tener entre 5 y 200 caracteres")
    private String domicilio;

    private String fotoUrl;

    @NotBlank(message = "La placa es obligatoria")
    @Pattern(regexp = ValidadorTaxista.REGEX_PLACA, message = "La placa debe tener el formato ABC-123")
    private String placaAuto;

    @Pattern(regexp = ValidadorTaxista.REGEX_MARCA_MODELO, message = "La marca del vehículo no es válida")
    private String marcaAuto;

    @Pattern(regexp = ValidadorTaxista.REGEX_MARCA_MODELO, message = "El modelo del vehículo no es válido")
    private String modeloAuto;

    @Pattern(regexp = ValidadorTaxista.REGEX_COLOR, message = "El color solo puede tener letras (2 a 40 caracteres)")
    private String colorAuto;

    private String fotoAutoUrl;

    @jakarta.validation.constraints.Min(1) @jakarta.validation.constraints.Max(20)
    private Integer capacidadPasajeros;
    private Boolean aceptaNinos;
    private Boolean aceptaMascotas;
    private Boolean vehiculoAccesible;
}
