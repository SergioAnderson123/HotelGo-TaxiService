package com.hotelgo.taxiservice.fotos;

/** El almacenamiento de fotos no esta configurado o la Lambda no responde: la API contesta 503. */
public class FotosNoDisponiblesException extends RuntimeException {

    public FotosNoDisponiblesException(String mensaje) {
        super(mensaje);
    }

    public FotosNoDisponiblesException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
