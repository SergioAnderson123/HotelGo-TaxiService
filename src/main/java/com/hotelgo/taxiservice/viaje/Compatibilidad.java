package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.taxista.Taxista;

/** Qué pedidos puede cubrir el vehículo de un taxista. */
public final class Compatibilidad {

    private Compatibilidad() {
    }

    /** @return por qué el vehículo no puede llevar ese pedido, o null si sí puede. */
    public static String motivoDeRechazo(Taxista taxista, Viaje viaje) {
        int pasajeros = viaje.getCantidadPasajeros() != null ? viaje.getCantidadPasajeros() : 1;
        if (pasajeros > taxista.capacidadEfectiva()) {
            return "Tu vehículo admite hasta " + taxista.capacidadEfectiva() + " pasajeros";
        }
        if (positivo(viaje.getCantidadNinos()) && Boolean.FALSE.equals(taxista.getAceptaNinos())) {
            return "Tu vehículo no está habilitado para viajar con niños";
        }
        if (positivo(viaje.getCantidadMascotas()) && !Boolean.TRUE.equals(taxista.getAceptaMascotas())) {
            return "Tu vehículo no está habilitado para llevar mascotas";
        }
        if (Boolean.TRUE.equals(viaje.getRequiereAccesible()) && !Boolean.TRUE.equals(taxista.getVehiculoAccesible())) {
            return "Tu vehículo no está adaptado para personas con discapacidad";
        }
        return null;
    }

    private static boolean positivo(Integer n) {
        return n != null && n > 0;
    }
}
