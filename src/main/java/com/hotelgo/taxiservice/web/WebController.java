package com.hotelgo.taxiservice.web;

import com.hotelgo.taxiservice.auth.AuthController;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.taxista.TipoDocumento;
import com.hotelgo.taxiservice.taxista.dto.TaxistaResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
@RequiredArgsConstructor
public class WebController {

    private final TaxistaService taxistaService;
    private final EmailService emailService;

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
    @GetMapping({"/login-admin", "/login"})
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
        if (taxistaIdObj == null && session.getAttribute("usuario") instanceof com.hotelgo.taxiservice.auth.Usuario u) {
            taxistaIdObj = u.getTaxistaId();
            if (taxistaIdObj != null) {
                session.setAttribute(AuthController.SESSION_TAXISTA, taxistaIdObj);
            }
        }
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

    /** Consulta y actualización de la información y el estado de un conductor (Superadmin). */
    @GetMapping("/consulta-conductor")
    public String consultaConductor() {
        return "consulta-conductor";
    }

    /** Cuentas de administrador de hotel y sus contraseñas temporales (Superadmin). */
    @GetMapping("/administradores")
    public String administradores() {
        return "administradores";
    }

    /** Pantalla obligatoria en el primer ingreso con una contraseña temporal. */
    @GetMapping("/cambiar-password")
    public String cambiarPassword() {
        return "cambiar-password";
    }

    @GetMapping("/viajes")
    public String viajes() {
        return "viajes";
    }

    @GetMapping("/hoteles")
    public String hoteles() {
        return "redirect:/dashboard";
    }

    @GetMapping("/configuracion")
    public String configuracion() {
        return "configuracion";
    }

    @GetMapping("/perfil")
    public String perfil() {
        return "perfil";
    }

    /** Vista previa directa del diseño del correo de aprobación/habilitación en el navegador. */
    @GetMapping(value = "/email-preview/aprobacion", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String previewEmailAprobacion() {
        Taxista mock = new Taxista();
        mock.setId(1L);
        mock.setNombres("Carlos");
        mock.setApellidos("Mendoza Rivera");
        mock.setTipoDocumento(TipoDocumento.DNI);
        mock.setNumeroDocumento("72849102");
        mock.setCorreoElectronico("carlos.mendoza@email.com");
        mock.setTelefono("+51 987 654 321");
        mock.setDomicilio("Av. Larco 456, Miraflores, Lima");
        mock.setPlacaAuto("ABC-123");
        mock.setEstado(EstadoTaxista.HABILITADO);
        return emailService.generarHtmlAprobacion(mock);
    }

    /** Vistas previas de los demás correos (datos de ejemplo), para revisar el diseño sin enviarlos. */
    @GetMapping(value = "/email-preview/{tipo}", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String previewEmail(@org.springframework.web.bind.annotation.PathVariable String tipo) {
        Taxista mock = new Taxista();
        mock.setNombres("Carlos");
        mock.setApellidos("Mendoza Rivera");
        mock.setTipoDocumento(TipoDocumento.DNI);
        mock.setNumeroDocumento("72849102");
        mock.setPlacaAuto("ABC-123");
        com.hotelgo.taxiservice.auth.Usuario admin = new com.hotelgo.taxiservice.auth.Usuario();
        admin.setNombres("María Elena");
        admin.setApellidos("Rojas Vega");
        admin.setCorreo("maria@hotel.com");
        return switch (tipo) {
            case "bienvenida-admin" -> emailService.generarHtmlBienvenidaAdmin(admin, "Ejemplo123x", "Kuntur Wasi Boutique", false);
            case "clave-restablecida" -> emailService.generarHtmlBienvenidaAdmin(admin, "Ejemplo123x", "Kuntur Wasi Boutique", true);
            case "solicitud-recibida" -> emailService.generarHtmlSolicitudRecibida(mock);
            case "solicitud-rechazada" -> emailService.generarHtmlDeshabilitacion(mock, true);
            case "cuenta-deshabilitada" -> emailService.generarHtmlDeshabilitacion(mock, false);
            default -> throw new com.hotelgo.taxiservice.common.ResourceNotFoundException("Vista previa no disponible: " + tipo);
        };
    }
}
