package com.hotelgo.taxiservice.email;

import com.hotelgo.taxiservice.auth.Usuario;
import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TipoDocumento;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.LocalDate;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private org.springframework.mail.javamail.JavaMailSender mailSender;

    private EmailService emailService;
    private TemplateEngine templateEngine;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        this.templateEngine = engine;

        this.emailService = new EmailService(mailSender, templateEngine);
    }

    private Taxista crearTaxistaEjemplo() {
        Taxista taxista = new Taxista();
        taxista.setId(10L);
        taxista.setNombres("Juan Carlos");
        taxista.setApellidos("Perez Gonzales");
        taxista.setTipoDocumento(TipoDocumento.DNI);
        taxista.setNumeroDocumento("45678901");
        taxista.setFechaNacimiento(LocalDate.of(1990, 5, 15));
        taxista.setCorreoElectronico("juan.perez@test.com");
        taxista.setTelefono("+51 987654321");
        taxista.setDomicilio("Av. Arequipa 1234, Lima");
        taxista.setPlacaAuto("XYZ-789");
        taxista.setEstado(EstadoTaxista.HABILITADO);
        return taxista;
    }

    @Test
    void generarHtmlAprobacion_DebeIncluirDatosDelTaxistaYEsteticaHotelGo() {
        Taxista taxista = crearTaxistaEjemplo();

        String html = emailService.generarHtmlAprobacion(taxista);

        assertNotNull(html);
        assertTrue(html.contains("Juan Carlos"), "El HTML debe contener el nombre");
        assertTrue(html.contains("Perez Gonzales"), "El HTML debe contener el apellido");
        assertTrue(html.contains("XYZ-789"), "El HTML debe contener la placa");
        assertTrue(html.contains("45678901"), "El HTML debe contener el número de documento");
        assertTrue(html.contains("juan.perez@test.com"), "El HTML debe contener el correo");
        assertTrue(html.contains("HotelGo"), "El HTML debe tener la marca HotelGo");
        assertTrue(html.contains("TAXI SERVICE"), "El HTML debe tener el subtítulo TAXI SERVICE");
        assertTrue(html.contains("#D4A35B"), "El HTML debe contener el color dorado representativo");
        assertTrue(html.contains("#1F1C18"), "El HTML debe contener el color oscuro de la marca");
        assertTrue(html.contains("HABILITADA"), "El HTML debe indicar que la cuenta está habilitada");
    }

    @Test
    void enviarNotificacionAprobacion_ConMailSender_DebeEnviarMimeMessage() {
        Taxista taxista = crearTaxistaEjemplo();
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        emailService.enviarNotificacionAprobacion(taxista);

        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void enviarNotificacionAprobacion_SinMailSender_NoDebeLanzarExcepcion() {
        EmailService serviceSinSender = new EmailService(null, templateEngine);
        Taxista taxista = crearTaxistaEjemplo();

        assertDoesNotThrow(() -> serviceSinSender.enviarNotificacionAprobacion(taxista));
    }

    @Test
    void enviarNotificacionAprobacion_TaxistaNuloOCorreoVacio_NoDebeLanzarExcepcion() {
        Taxista vacio = new Taxista();
        assertDoesNotThrow(() -> emailService.enviarNotificacionAprobacion(null));
        assertDoesNotThrow(() -> emailService.enviarNotificacionAprobacion(vacio));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    // ───────── Correos nuevos ─────────

    private Usuario adminEjemplo() {
        Usuario u = new Usuario();
        u.setNombres("María Elena");
        u.setApellidos("Rojas Vega");
        u.setCorreo("maria@hotelcusco.com");
        return u;
    }

    @Test
    void bienvenidaAdministrador_LlevaLaClaveTemporalElCorreoYElHotel() {
        String html = emailService.generarHtmlBienvenidaAdmin(adminEjemplo(), "Temporal123", "Kuntur Wasi", false);

        assertTrue(html.contains("Temporal123"), "Debe incluir la contraseña temporal");
        assertTrue(html.contains("maria@hotelcusco.com"));
        assertTrue(html.contains("Kuntur Wasi"));
        assertTrue(html.contains("María Elena"));
        assertTrue(html.contains("/login-admin"), "Debe llevar el enlace para iniciar sesión");
        assertTrue(html.contains("TAXI SERVICE"));
    }

    @Test
    void bienvenidaAdministrador_RestablecidaCambiaElTexto() {
        String html = emailService.generarHtmlBienvenidaAdmin(adminEjemplo(), "Otra1234567", null, true);
        assertTrue(html.contains("ACCESO RESTABLECIDO"));
        assertTrue(html.contains("Otra1234567"));
    }

    @Test
    void solicitudRecibida_ResumeLosDatosYElEstadoPendiente() {
        String html = emailService.generarHtmlSolicitudRecibida(crearTaxistaEjemplo());
        assertTrue(html.contains("Juan Carlos"));
        assertTrue(html.contains("XYZ-789"));
        assertTrue(html.contains("PENDIENTE DE APROBACIÓN"));
    }

    @Test
    void deshabilitacion_DistingueRechazoDeSuspension() {
        String rechazo = emailService.generarHtmlDeshabilitacion(crearTaxistaEjemplo(), true);
        String suspension = emailService.generarHtmlDeshabilitacion(crearTaxistaEjemplo(), false);
        assertTrue(rechazo.contains("No pudimos aprobar tu solicitud"));
        assertTrue(suspension.contains("Tu cuenta fue deshabilitada"));
        assertTrue(suspension.contains("XYZ-789"));
    }

    @Test
    void bienvenidaAdministrador_ConMailSender_EnviaElCorreoAlAdministrador() {
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        emailService.enviarBienvenidaAdministrador(adminEjemplo(), "Temporal123", "Kuntur Wasi", false);

        verify(mailSender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void correosNuevos_SinDestinatarioNoLanzanExcepcion() {
        assertDoesNotThrow(() -> emailService.enviarSolicitudRecibida(new Taxista()));
        assertDoesNotThrow(() -> emailService.enviarNotificacionDeshabilitacion(null, false));
        assertDoesNotThrow(() -> emailService.enviarBienvenidaAdministrador(new Usuario(), "x", null, false));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }
}
