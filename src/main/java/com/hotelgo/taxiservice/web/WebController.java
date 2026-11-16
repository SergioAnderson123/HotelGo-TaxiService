package com.hotelgo.taxiservice.web;

import com.hotelgo.taxiservice.auth.AuthController;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@RequiredArgsConstructor
public class WebController {

    private final TaxistaService taxistaService;

    /** Landing page pública con opciones para Iniciar Sesión como Superadmin y Registrarse como Taxista. */
    @GetMapping("/")
    public String index() {
        return "landing";
    }

    @GetMapping("/landing")
    public String landing() {
        return "landing";
    }

    /** Cierra la sesión activa. */
    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/landing";
    }

    /** Formulario de inicio de sesión para el Superadmin y Taxistas. */
    @GetMapping("/login-admin")
    public String loginAdmin() {
        return "login-admin";
    }

    /** Portal y formulario de autoregistro independiente para conductores. */
    @GetMapping("/registro-taxista")
    public String registroTaxista() {
        return "registro-taxista";
    }

    /** Portal para que los taxistas consulten su estado y actualicen su perfil automáticamente. */
    @GetMapping("/perfil-taxista")
    public String perfilTaxista(HttpSession session, Model model) {
        Object taxistaIdObj = session.getAttribute(AuthController.SESSION_TAXISTA);
        if (taxistaIdObj instanceof Long taxistaId) {
            try {
                TaxistaResponse taxista = taxistaService.obtener(taxistaId);
                model.addAttribute("taxista", taxista);
                return "perfil-taxista";
            } catch (Exception e) {
                // Si el taxista no existe o hubo error, enviar a login
            }
        }
        // Si no hay sesión activa como taxista, redirigir al portal de acceso
        return "redirect:/login-admin";
    }

    /** Consola de administración para el Superadmin. */
    @GetMapping("/dashboard")
    public String dashboard() {
        return "dashboard";
    }

    /** Solicitudes de autoregistro pendientes de evaluación para el Superadmin. */
    @GetMapping("/aprobaciones")
    public String aprobaciones() {
        return "aprobaciones";
    }

    /** Listado y gestión de conductores aprobados para el Superadmin. */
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
