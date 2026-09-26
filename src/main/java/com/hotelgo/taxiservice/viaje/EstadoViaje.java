package com.hotelgo.taxiservice.viaje;

import java.util.EnumSet;
import java.util.Set;

/**
 * Estados del servicio de taxi hotel → aeropuerto (plan de proyecto):
 * SOLICITADO → ASIGNADO → EN_CAMINO → EN_TRASLADO → FINALIZADO.
 * CANCELADO solo es posible antes de que el taxista salga a recoger al cliente.
 */
public enum EstadoViaje {
    SOLICITADO,
    ASIGNADO,
    EN_CAMINO,
    EN_TRASLADO,
    FINALIZADO,
    CANCELADO;

    /** Estados en los que el taxista está ocupado con el servicio. */
    public static final Set<EstadoViaje> ACTIVOS = EnumSet.of(ASIGNADO, EN_CAMINO, EN_TRASLADO);

    /** Estados en los que el servicio sigue abierto (aún no terminó ni se canceló). */
    public static final Set<EstadoViaje> ABIERTOS = EnumSet.of(SOLICITADO, ASIGNADO, EN_CAMINO, EN_TRASLADO);

    /**
     * Siguiente estado que el propio taxista puede marcar desde la app.
     * ASIGNADO se obtiene al aceptar y FINALIZADO solo al validar el QR.
     */
    public EstadoViaje siguienteManual() {
        return switch (this) {
            case ASIGNADO -> EN_CAMINO;
            case EN_CAMINO -> EN_TRASLADO;
            default -> null;
        };
    }
}
