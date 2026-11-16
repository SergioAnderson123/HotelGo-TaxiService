package com.hotelgo.taxiservice.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class WebController {

    /** Landing page pública con opciones para Iniciar Sesión como Superadmin y Registrarse como Taxista. */
    @GetMapping("/")
    public String index() {
        return "landing";
    }

    @GetMapping("/landing")
    public String landing() {
        return "landing";
    }

    /** Cierra la sesión del superadmin. */
    @GetMapping("/logout")
    public String logout(jakarta.servlet.http.HttpSession session) {
        session.invalidate();
        return "redirect:/landing";
    }

    /** Formulario de inicio de sesión para el Superadmin. */
    @GetMapping("/login-admin")
    public String loginAdmin() {
        return "login-admin";
    }

    /** Portal y formulario de autoregistro independiente para conductores. */
    @GetMapping("/registro-taxista")
    public String registroTaxista() {
        return "registro-taxista";
    }

    /** Portal para que los taxistas consulten su estado y actualicen su perfil. */
    @GetMapping("/perfil-taxista")
    public String perfilTaxista() {
        return "perfil-taxista";
    }

    /** Consola de administración para el Superadmin. */
    @GetMapping("/dashboard")
    public String dashboard() {
        return "dashboard";
    }

    /** Módulo de aprobación y listado general de conductores para el Superadmin. */
    @GetMapping("/conductores")
    public String conductores() {
        return "conductores";
    }

    @GetMapping("/viajes")
    public String viajes() {
        return "viajes";
    }

    @GetMapping("/hoteles")
    public String hoteles() {
        return "hoteles";
    }

    @GetMapping("/configuracion")
    public String configuracion() {
        return "configuracion";
    }

    @GetMapping("/perfil")
    public String perfil() {
        return "perfil";
    }
}
