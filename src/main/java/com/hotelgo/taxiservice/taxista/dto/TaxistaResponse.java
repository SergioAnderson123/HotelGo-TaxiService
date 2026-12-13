package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.common.FechaLimaSerializer;
import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TipoDocumento;
import lombok.Getter;
import tools.jackson.databind.annotation.JsonSerialize;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * DTO de respuesta con la información completa del taxista para
 * la API REST, la aplicación móvil y el módulo de gestión/aprobación web.
 */
@Getter
public class TaxistaResponse {

    private final Long id;
    private final String firebaseUid;
    private final String nombres;
    private final String apellidos;
    private final TipoDocumento tipoDocumento;
    private final String numeroDocumento;
    private final LocalDate fechaNacimiento;
    private final String correoElectronico;
    private final String telefono;
    private final String domicilio;
    private final String fotoUrl;
    private final String placaAuto;
    private final String marcaAuto;
    private final String modeloAuto;
    private final String colorAuto;
    private final String fotoAutoUrl;
    private final EstadoTaxista estado;
    private final boolean habilitado;
    @JsonSerialize(using = FechaLimaSerializer.class)
    private final LocalDateTime fechaRegistro;
    private final Double valoracionPromedio;
    private final int capacidadPasajeros;
    private final boolean aceptaNinos;
    private final boolean aceptaMascotas;
    private final boolean vehiculoAccesible;

    public TaxistaResponse(Taxista taxista, Double valoracionPromedio) {
        this.id = taxista.getId();
        this.firebaseUid = taxista.getFirebaseUid();
        this.nombres = taxista.getNombres();
        this.apellidos = taxista.getApellidos();
        this.tipoDocumento = taxista.getTipoDocumento();
        this.numeroDocumento = taxista.getNumeroDocumento();
        this.fechaNacimiento = taxista.getFechaNacimiento();
        this.correoElectronico = taxista.getCorreoElectronico();
        this.telefono = taxista.getTelefono();
        this.domicilio = taxista.getDomicilio();
        this.fotoUrl = taxista.getFotoUrl();
        this.placaAuto = taxista.getPlacaAuto();
        this.marcaAuto = taxista.getMarcaAuto();
        this.modeloAuto = taxista.getModeloAuto();
        this.colorAuto = taxista.getColorAuto();
        this.fotoAutoUrl = taxista.getFotoAutoUrl();
        this.estado = taxista.getEstado();
        this.habilitado = taxista.getEstado() == EstadoTaxista.HABILITADO;
        this.fechaRegistro = taxista.getFechaRegistro();
        this.valoracionPromedio = valoracionPromedio;
        this.capacidadPasajeros = taxista.capacidadEfectiva();
        this.aceptaNinos = !Boolean.FALSE.equals(taxista.getAceptaNinos());
        this.aceptaMascotas = Boolean.TRUE.equals(taxista.getAceptaMascotas());
        this.vehiculoAccesible = Boolean.TRUE.equals(taxista.getVehiculoAccesible());
    }
}
