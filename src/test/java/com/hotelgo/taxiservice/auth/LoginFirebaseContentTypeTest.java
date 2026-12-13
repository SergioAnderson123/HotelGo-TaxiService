package com.hotelgo.taxiservice.auth;

import com.hotelgo.taxiservice.taxista.EstadoTaxista;
import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La app Android llama a POST /api/auth/firebase SIN cuerpo (solo el header Authorization). Con cualquier
 * Content-Type que llegue (ninguno, JSON, octet-stream, formulario...) el servidor debe responder con la logica
 * del login y nunca con 415 Unsupported Media Type.
 */
@ExtendWith(MockitoExtension.class)
class LoginFirebaseContentTypeTest {

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private TaxistaRepository taxistaRepository;
    @Mock
    private TaxistaService taxistaService;
    @Mock
    private BCryptPasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private FirebaseTokenService firebaseTokenService;
    @Mock
    private FirebaseAdminService firebaseAdminService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        AuthController controller = new AuthController(usuarioRepository, taxistaRepository, taxistaService,
                passwordEncoder, jwtService, firebaseTokenService, firebaseAdminService);
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static final String[] TIPOS = {null, "application/json", "application/octet-stream", "text/plain",
            "application/x-www-form-urlencoded"};

    private static MockHttpServletRequestBuilder peticion(String tipo) {
        MockHttpServletRequestBuilder b = post("/api/auth/firebase").header("Authorization", "Bearer token-de-prueba");
        return tipo == null ? b : b.contentType(MediaType.parseMediaType(tipo));
    }

    @Test
    void tokenInvalidoResponde401NuncaUn415() throws Exception {
        lenient().when(firebaseTokenService.verificar(any())).thenReturn(Optional.empty());
        for (String tipo : TIPOS) {
            mvc.perform(peticion(tipo)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void taxistaHabilitadoEntraConCualquierContentType() throws Exception {
        Taxista t = new Taxista();
        t.setId(7L);
        t.setFirebaseUid("uid-7");
        t.setNombres("Harold");
        t.setApellidos("Cueva");
        t.setCorreoElectronico("h@x.com");
        t.setEstado(EstadoTaxista.HABILITADO);
        Usuario u = new Usuario();
        u.setId(70L);
        u.setRol(Rol.TAXISTA);
        u.setTaxistaId(7L);

        lenient().when(firebaseTokenService.verificar(any()))
                .thenReturn(Optional.of(new FirebaseTokenService.FirebaseIdentity("uid-7", "h@x.com", true, "Harold", 1L, 2L)));
        lenient().when(taxistaRepository.findByFirebaseUid("uid-7")).thenReturn(Optional.of(t));
        lenient().when(usuarioRepository.findByTaxistaId(7L)).thenReturn(Optional.of(u));
        lenient().when(jwtService.generarToken(any())).thenReturn("jwt-propio");
        lenient().when(jwtService.getExpirationSeconds()).thenReturn(86400L);

        for (String tipo : TIPOS) {
            mvc.perform(peticion(tipo))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.habilitado").value(true))
                    .andExpect(jsonPath("$.taxistaId").value(7))
                    .andExpect(jsonPath("$.token").value("jwt-propio"));
        }
    }
}
