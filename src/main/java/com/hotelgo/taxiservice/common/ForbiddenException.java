package com.hotelgo.taxiservice.common;

/** Quien hace la operación no tiene permiso sobre el recurso (HTTP 403). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
