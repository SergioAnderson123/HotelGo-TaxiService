package com.hotelgo.taxiservice.auth;

public enum Rol {
    SUPERADMIN,
    TAXISTA,
    /** Huésped de la app móvil (autenticado con Firebase, sin registro en la web). */
    CLIENTE
}
