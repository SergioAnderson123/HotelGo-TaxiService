package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.taxista.Taxista;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompatibilidadTest {

    private static Viaje pedido(int pasajeros, int ninos, int mascotas, boolean accesible) {
        Viaje v = new Viaje();
        v.setCantidadPasajeros(pasajeros);
        v.setCantidadNinos(ninos);
        v.setCantidadMascotas(mascotas);
        v.setRequiereAccesible(accesible);
        return v;
    }

    @Test
    void unVehiculoSinDatosLlevaHastaCuatroConNinosPeroSinMascotasNiAdaptacion() {
        Taxista t = new Taxista();
        assertNull(Compatibilidad.motivoDeRechazo(t, pedido(4, 2, 0, false)));
        assertNotNull(Compatibilidad.motivoDeRechazo(t, pedido(5, 0, 0, false)));
        assertNotNull(Compatibilidad.motivoDeRechazo(t, pedido(1, 0, 1, false)));
        assertNotNull(Compatibilidad.motivoDeRechazo(t, pedido(1, 0, 0, true)));
    }

    @Test
    void respetaLoQueDeclaraElTaxista() {
        Taxista t = new Taxista();
        t.setCapacidadPasajeros(6);
        t.setAceptaNinos(false);
        t.setAceptaMascotas(true);
        t.setVehiculoAccesible(true);
        assertNull(Compatibilidad.motivoDeRechazo(t, pedido(6, 0, 1, true)));
        assertNotNull(Compatibilidad.motivoDeRechazo(t, pedido(2, 1, 0, false)));
    }

    @Test
    void losPedidosAntiguosSinRequisitosLosPuedeTomarCualquiera() {
        assertNull(Compatibilidad.motivoDeRechazo(new Taxista(), new Viaje()));
    }
}
