package com.hotelgo.taxiservice.viaje.dto;

import com.hotelgo.taxiservice.viaje.EstadoViaje;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Cuerpos de las acciones que hace el taxista desde la app móvil. Por ahora el taxista
 * se identifica con su id; cuando haya autenticación saldrá del token.
 */
public final class AccionTaxistaRequest {

    private AccionTaxistaRequest() {
    }

    @Getter
    @Setter
    public static class Aceptar {
        @NotNull
        private Long taxistaId;
    }

    @Getter
    @Setter
    public static class CambiarEstado {
        @NotNull
        private Long taxistaId;

        @NotNull
        private EstadoViaje estado;
    }

    @Getter
    @Setter
    public static class Ubicacion {
        @NotNull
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
        @NotNull
        private Long taxistaId;

        @NotBlank
        private String codigoQr;
    }
}
