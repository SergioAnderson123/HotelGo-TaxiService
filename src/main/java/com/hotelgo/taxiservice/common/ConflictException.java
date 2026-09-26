package com.hotelgo.taxiservice.common;

/** La operación no es válida para el estado actual del recurso (HTTP 409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
