package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.taxista.TipoDocumento;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/**
 * DTO para la actualización de datos personales y del vehículo del taxista.
 */
@Getter
@Setter
public class TaxistaActualizarRequest {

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
