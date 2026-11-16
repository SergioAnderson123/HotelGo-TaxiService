package com.hotelgo.taxiservice.viaje.dto;

import com.hotelgo.taxiservice.viaje.EstadoViaje;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Cuerpos de las acciones que hace el taxista desde la app móvil.
 * Si la petición incluye un token JWT ({@code Authorization: Bearer <token>}),
 * {@code taxistaId} se extrae automáticamente del token y es opcional en el body.
 */
public final class AccionTaxistaRequest {

    private AccionTaxistaRequest() {
    }

    @Getter
    @Setter
    public static class Aceptar {
        private Long taxistaId;
    }

    @Getter
    @Setter
    public static class CambiarEstado {
        private Long taxistaId;

        @NotNull
        private EstadoViaje estado;
    }

    @Getter
    @Setter
    public static class Ubicacion {
        private Long taxistaId;

        @NotNull
        @DecimalMin("-90") @DecimalMax("90")
        private Double latitud;

        @NotNull
        @DecimalMin("-180") @DecimalMax("180")
        private Double longitud;
    }

    @Getter
    @Setter
    public static class Finalizar {
        private Long taxistaId;

        @NotBlank
        private String codigoQr;
    }
}
