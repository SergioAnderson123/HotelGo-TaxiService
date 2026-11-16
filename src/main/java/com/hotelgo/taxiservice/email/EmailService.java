package com.hotelgo.taxiservice.email;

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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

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

        try {
            String htmlContent = generarHtmlAprobacion(taxista);
            String destinatario = taxista.getCorreoElectronico().trim();
            String asunto = "¡Tu cuenta ha sido aprobada! Bienvenido a HotelGo Taxi Service";

            if (mailSender == null) {
                log.info("📧 [SIMULACIÓN CORREO] Para: {} | Asunto: {} | El taxista {} ha sido habilitado con éxito. "
                        + "(Configure 'spring.mail.host' en application.properties para activar el servidor SMTP)",
                        destinatario, asunto, taxista.getNombres() + " " + taxista.getApellidos());
                return;
            }

            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());

            helper.setTo(destinatario);
            helper.setFrom(new InternetAddress(mailFrom, mailFromName, StandardCharsets.UTF_8.name()));
            helper.setSubject(asunto);
            helper.setText(htmlContent, true);

            mailSender.send(message);
            log.info("✅ Correo de habilitación enviado exitosamente a: {}", destinatario);

        } catch (Exception e) {
            log.error("❌ Error al enviar correo de habilitación a {}: {}", taxista.getCorreoElectronico(), e.getMessage());
            // No relanzamos para evitar que una falla temporal de SMTP afecte la aprobación en BD
        }
    }

    /**
     * Renderiza la plantilla Thymeleaf con la información del taxista y el estilo visual de HotelGo.
     */
    public String generarHtmlAprobacion(Taxista taxista) {
        Context context = new Context(new Locale("es", "PE"));
        context.setVariable("taxista", taxista);
        context.setVariable("appUrl", appUrl);
        context.setVariable("loginUrl", appUrl + "/login-admin");
        
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("d 'de' MMMM, yyyy", new Locale("es", "PE"));
        context.setVariable("fechaAprobacion", LocalDate.now().format(formatter));

        return templateEngine.process("email/aprobacion-taxista", context);
    }
}
