package com.hotelgo.taxiservice.auth;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Expone el superadmin logueado (desde la BD) a todas las vistas como ${adminActual}. */
@ControllerAdvice(assignableTypes = com.hotelgo.taxiservice.web.WebController.class)
@RequiredArgsConstructor
public class AdminAdvice {

    private final UsuarioRepository usuarioRepository;

    @ModelAttribute("adminActual")
    public Usuario adminActual(HttpSession session) {
        if (session == null) return null;
        Object u = session.getAttribute("usuario");
        if (u instanceof Usuario usuario && usuario.getRol() == Rol.SUPERADMIN) {
            return usuario;
        }
        Object id = session.getAttribute(AuthController.SESSION_ADMIN);
        return id instanceof Long l ? usuarioRepository.findById(l).orElse(null) : null;
    }
}