package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.taxista.TipoDocumento;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** Datos que el taxista completa al autoregistrarse desde la aplicación web. */
@Getter
@Setter
public class TaxistaRegistroRequest {

    /** UID único generado por Firebase Authentication al crear la cuenta. */
    private String firebaseUid;

    @NotBlank
    private String nombres;

    @NotBlank
    private String apellidos;

    @NotNull
    private TipoDocumento tipoDocumento;

    @NotBlank
    private String numeroDocumento;

    @NotNull
    private LocalDate fechaNacimiento;

    @NotBlank
    @Email
    private String correoElectronico;

    @Size(min = 6, message = "La contraseña debe tener al menos 6 caracteres")
    private String password;

    @NotBlank
    private String telefono;

    @NotBlank
    private String domicilio;

    private String fotoUrl;

    @NotBlank
    private String placaAuto;

    private String marcaAuto;

    private String modeloAuto;

    private String colorAuto;

    private String fotoAutoUrl;
}
