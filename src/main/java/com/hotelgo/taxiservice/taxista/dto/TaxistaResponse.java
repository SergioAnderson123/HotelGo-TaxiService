package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import lombok.Getter;

/**
 * Lo que la API expone hacia la app móvil principal — nunca se expone la
 * entidad JPA directamente para no filtrar campos internos ni acoplar el
 * contrato REST a la estructura de la base de datos.
 */
@Getter
public class TaxistaResponse {

    private final Long id;
    private final String nombres;
    private final String apellidos;
    private final String telefono;
    private final String fotoUrl;
    private final String placaAuto;
    private final String fotoAutoUrl;
    private final EstadoTaxista estado;
    private final Double valoracionPromedio;

    public TaxistaResponse(Taxista taxista, Double valoracionPromedio) {
        this.id = taxista.getId();
        this.nombres = taxista.getNombres();
        this.apellidos = taxista.getApellidos();
        this.telefono = taxista.getTelefono();
        this.fotoUrl = taxista.getFotoUrl();
        this.placaAuto = taxista.getPlacaAuto();
        this.fotoAutoUrl = taxista.getFotoAutoUrl();
        this.estado = taxista.getEstado();
        this.valoracionPromedio = valoracionPromedio;
    }
}
