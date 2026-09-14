package com.hotelgo.taxiservice.taxista;

/**
 * PENDIENTE: recién autoregistrado, esperando aprobación del Superadmin.
 * HABILITADO: puede prestar servicios de taxi.
 * DESHABILITADO: aprobado alguna vez pero desactivado por el Superadmin.
 */
public enum EstadoTaxista {
    PENDIENTE,
    HABILITADO,
    DESHABILITADO
}
