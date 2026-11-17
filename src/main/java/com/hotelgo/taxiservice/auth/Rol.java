package com.hotelgo.taxiservice.auth;

public enum Rol {
    SUPERADMIN,
    /** Administrador de un hotel aliado: consulta y gestiona los servicios de taxi de su hotel. */
    ADMIN_HOTEL,
    TAXISTA,
    /** Huésped de la app móvil (autenticado con Firebase, sin registro en la web). */
    CLIENTE
}
