package com.hotelgo.taxiservice.email;

import com.hotelgo.taxiservice.auth.Usuario;
import com.hotelgo.taxiservice.common.ZonaHoraria;
import com.hotelgo.taxiservice.taxista.Taxista;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;

    @Value("${hotelgo.mail.from:notificaciones@hotelgo.com}")
    private String mailFrom;

    @Value("${hotelgo.mail.from-name:HotelGo Taxi Service}")
    private String mailFromName;

    @Value("${hotelgo.mail.app-url:http://localhost:8080}")
    private String appUrl;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @jakarta.annotation.PostConstruct
    void avisarEstadoDelCorreo() {
        if (correoConfigurado() && mailPassword != null && !mailPassword.isBlank()) {
            log.info("📧 Correo configurado: se enviará como {} (MAIL_USERNAME/MAIL_PASSWORD definidos).", mailUsername);
        } else {
            log.warn("📧 Correo SIN configurar: define MAIL_USERNAME y MAIL_PASSWORD (archivo .env o variables de entorno). "
                    + "Mientras tanto los correos solo se anotan en el log y no se envían.");
        }
    }

    /** true si hay un servidor SMTP con usuario configurado (si no, los correos solo se anotan en el log). */
    public boolean correoConfigurado() {
        return mailSender != null && mailUsername != null && !mailUsername.isBlank()
                && mailPassword != null && !mailPassword.isBlank();
    }

    public EmailService(@Autowired(required = false) JavaMailSender mailSender,
                        TemplateEngine templateEngine) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
    }

    /**
     * Envía de forma asíncrona el correo de habilitación y bienvenida al taxista cuando es aprobado por el Superadmin.
     */
    @Async
    public void enviarNotificacionAprobacion(Taxista taxista) {
        if (taxista == null || taxista.getCorreoElectronico() == null || taxista.getCorreoElectronico().isBlank()) {
            log.warn("⚠️ No se puede enviar correo de aprobación: taxista o correo nulo.");
            return;
        }
        enviar(taxista.getCorreoElectronico(), "¡Tu cuenta ha sido aprobada! Bienvenido a HotelGo Taxi Service",
                () -> generarHtmlAprobacion(taxista), "habilitación");
    }

    /** Acuse de recibo al taxista que acaba de registrarse: su solicitud queda pendiente de aprobación. */
    @Async
    public void enviarSolicitudRecibida(Taxista taxista) {
        if (taxista == null || vacio(taxista.getCorreoElectronico())) {
            return;
        }
        enviar(taxista.getCorreoElectronico(), "Recibimos tu solicitud de registro en HotelGo Taxi Service",
                () -> generarHtmlSolicitudRecibida(taxista), "solicitud recibida");
    }

    /** Aviso al taxista cuando el Superadmin rechaza su solicitud o deshabilita su cuenta. */
    @Async
    public void enviarNotificacionDeshabilitacion(Taxista taxista, boolean solicitudRechazada) {
        if (taxista == null || vacio(taxista.getCorreoElectronico())) {
            return;
        }
        String asunto = solicitudRechazada
                ? "Actualización sobre tu solicitud en HotelGo Taxi Service"
                : "Tu cuenta de conductor fue deshabilitada";
        enviar(taxista.getCorreoElectronico(), asunto,
                () -> generarHtmlDeshabilitacion(taxista, solicitudRechazada), "deshabilitación");
    }

    /**
     * Bienvenida al administrador que el Superadmin acaba de crear (o al que le restableció la clave):
     * lleva su contraseña temporal, que deberá cambiar en el primer inicio de sesión.
     */
    @Async
    public void enviarBienvenidaAdministrador(Usuario admin, String passwordTemporal, String hotelNombre,
                                              boolean restablecida) {
        if (admin == null || vacio(admin.getCorreo())) {
            return;
        }
        String cuenta = admin.getRol() == com.hotelgo.taxiservice.auth.Rol.SUPERADMIN ? "superadministrador" : "administrador";
        String asunto = restablecida
                ? "Tu contraseña temporal de HotelGo Taxi Service"
                : "Bienvenido a HotelGo Taxi Service: tu cuenta de " + cuenta + " está lista";
        enviar(admin.getCorreo(), asunto,
                () -> generarHtmlBienvenidaAdmin(admin, passwordTemporal, hotelNombre, restablecida),
                "bienvenida de administrador");
    }

    // ───────────────────────── Plantillas ─────────────────────────

    /** Plantilla institucional del correo de aprobación (con los datos del taxista). */
    public String generarHtmlAprobacion(Taxista taxista) {
        Context context = new Context(new Locale("es", "PE"));
        context.setVariable("taxista", taxista);
        context.setVariable("appUrl", appUrl);
        context.setVariable("loginUrl", appUrl + "/login-admin");

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("d 'de' MMMM, yyyy", new Locale("es", "PE"));
        context.setVariable("fechaAprobacion", ZonaHoraria.hoyEnLima().format(formatter));

        return templateEngine.process("email/aprobacion-taxista", context);
    }

    public String generarHtmlSolicitudRecibida(Taxista t) {
        Map<String, String> detalles = new LinkedHashMap<>();
        detalles.put("Conductor", t.getNombres() + " " + t.getApellidos());
        detalles.put("Documento", t.getTipoDocumento() + ": " + t.getNumeroDocumento());
        detalles.put("Placa del vehículo", t.getPlacaAuto());
        detalles.put("Estado", "PENDIENTE DE APROBACIÓN");
        return mensaje("Recibimos tu solicitud, " + t.getNombres(), "SOLICITUD RECIBIDA", "#FFF0E6", "#FF8A00",
                List.of("Gracias por registrarte en la red de conductores de HotelGo.",
                        "El Superadministrador revisará tu expediente y tus fotografías. Te avisaremos por este "
                                + "mismo correo cuando tu cuenta esté habilitada para recibir traslados."),
                null, null, detalles, null, null,
                "Si no fuiste tú quien hizo este registro, ignora este mensaje.");
    }

    public String generarHtmlDeshabilitacion(Taxista t, boolean solicitudRechazada) {
        Map<String, String> detalles = new LinkedHashMap<>();
        detalles.put("Conductor", t.getNombres() + " " + t.getApellidos());
        detalles.put("Placa del vehículo", t.getPlacaAuto());
        detalles.put("Estado", "DESHABILITADO");
        String titulo = solicitudRechazada ? "No pudimos aprobar tu solicitud" : "Tu cuenta fue deshabilitada";
        List<String> parrafos = solicitudRechazada
                ? List.of("Después de revisar tu expediente, el Superadministrador no aprobó tu solicitud por ahora.",
                        "Si crees que se trata de un error o quieres corregir tus datos, comunícate con la administración.")
                : List.of("El Superadministrador deshabilitó tu cuenta de conductor. Mientras esté deshabilitada "
                                + "no podrás iniciar sesión ni recibir solicitudes de traslado.",
                        "Si necesitas más información o crees que es un error, comunícate con la administración.");
        return mensaje(titulo, "CUENTA DESHABILITADA", "#FDE7E7", "#C62828", parrafos, null, null, detalles,
                null, null, null);
    }

    public String generarHtmlBienvenidaAdmin(Usuario admin, String passwordTemporal, String hotelNombre,
                                             boolean restablecida) {
        Map<String, String> detalles = new LinkedHashMap<>();
        detalles.put("Administrador", admin.getNombres() + " " + admin.getApellidos());
        detalles.put("Usuario (correo)", admin.getCorreo());
        if (!vacio(hotelNombre)) {
            detalles.put("Hotel", hotelNombre);
        }
        boolean superadmin = admin.getRol() == com.hotelgo.taxiservice.auth.Rol.SUPERADMIN;
        detalles.put("Rol", superadmin ? "Superadministrador" : "Administrador de hotel");
        List<String> parrafos = restablecida
                ? List.of("El Superadministrador restableció tu acceso a HotelGo Taxi Service.",
                        "Usa la contraseña temporal de abajo para iniciar sesión. El sistema te pedirá crear una "
                                + "contraseña nueva en tu primer ingreso.")
                : List.of(superadmin
                                ? "Te dieron acceso de superadministrador en HotelGo Taxi Service: podrás aprobar conductores, "
                                + "gestionar administradores y ver todos los servicios de taxi."
                                : "El Superadministrador creó tu cuenta de administrador en HotelGo Taxi Service. "
                                + "Desde el portal podrás consultar y gestionar los servicios de taxi de tu hotel.",
                        "Para entrar, usa tu correo y la contraseña temporal de abajo. El sistema te pedirá crear "
                                + "una contraseña nueva en tu primer ingreso.");
        return mensaje(restablecida ? "Tu contraseña temporal" : "¡Bienvenido a HotelGo, " + admin.getNombres() + "!",
                restablecida ? "ACCESO RESTABLECIDO" : "CUENTA CREADA", "#E3F2E1", "#2E7D32", parrafos,
                passwordTemporal, "Contraseña temporal", detalles, "Iniciar sesión →", appUrl + "/login-admin",
                "Por seguridad, no compartas esta contraseña y cámbiala apenas ingreses. Si no esperabas este "
                        + "correo, avisa al Superadministrador.");
    }

    private String mensaje(String titulo, String badge, String badgeFondo, String badgeColor, List<String> parrafos,
                           String destacado, String destacadoEtiqueta, Map<String, String> detalles,
                           String ctaTexto, String ctaUrl, String nota) {
        Context context = new Context(new Locale("es", "PE"));
        context.setVariable("titulo", titulo);
        context.setVariable("preheader", titulo);
        context.setVariable("badge", badge);
        context.setVariable("badgeFondo", badgeFondo);
        context.setVariable("badgeColor", badgeColor);
        context.setVariable("parrafos", parrafos);
        context.setVariable("destacado", destacado);
        context.setVariable("destacadoEtiqueta", destacadoEtiqueta);
        context.setVariable("detalles", detalles);
        context.setVariable("ctaTexto", ctaTexto);
        context.setVariable("ctaUrl", ctaUrl);
        context.setVariable("nota", nota);
        return templateEngine.process("email/mensaje", context);
    }

    // ───────────────────────── Envío ─────────────────────────

    private void enviar(String destinatario, String asunto, java.util.function.Supplier<String> html, String tipo) {
        try {
            String para = destinatario.trim();
            String contenido = html.get();

            if (mailSender == null) {
                log.info("📧 [SIMULACIÓN CORREO] Para: {} | Asunto: {} | Tipo: {} "
                                + "(Configure 'spring.mail.host' y MAIL_USERNAME/MAIL_PASSWORD para activar el envío real)",
                        para, asunto, tipo);
                return;
            }

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setTo(para);
            helper.setFrom(new InternetAddress(mailFrom, mailFromName, StandardCharsets.UTF_8.name()));
            helper.setSubject(asunto);
            helper.setText(contenido, true);

            mailSender.send(message);
            log.info("✅ Correo de {} enviado a: {}", tipo, para);
        } catch (Exception e) {
            // No relanzamos: una falla temporal de SMTP no debe deshacer lo que ya se guardó en la base
            log.error("❌ Error al enviar correo de {} a {}: {}", tipo, destinatario, e.getMessage());
        }
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }
}
