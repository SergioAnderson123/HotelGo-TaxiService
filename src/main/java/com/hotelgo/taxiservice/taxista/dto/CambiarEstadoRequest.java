package com.hotelgo.taxiservice.taxista.dto;

import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** Usado por el Superadmin para habilitar o deshabilitar a un taxista. */
@Getter
@Setter
public class CambiarEstadoRequest {

    @NotNull
    private EstadoTaxista estado;
}
