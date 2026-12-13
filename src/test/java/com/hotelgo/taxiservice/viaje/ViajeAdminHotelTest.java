package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.auth.UsuarioRepository;
import com.hotelgo.taxiservice.common.ForbiddenException;
import com.hotelgo.taxiservice.email.EmailService;
import com.hotelgo.taxiservice.hotel.Hotel;
import com.hotelgo.taxiservice.hotel.HotelRepository;
import com.hotelgo.taxiservice.taxista.CalificacionRepository;
import com.hotelgo.taxiservice.taxista.TaxistaRepository;
import com.hotelgo.taxiservice.taxista.TaxistaService;
import com.hotelgo.taxiservice.viaje.dto.SolicitarViajeRequest;
import com.hotelgo.taxiservice.viaje.dto.ViajeResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Rol ADMIN_HOTEL:
 * - Solo consulta y accede a los servicios de su propio hotel (por hotelId o nombre de hotel de respaldo).
 * - Solicitar un viaje asocia el hotelId automáticamente si coincide con el nombre en la tabla hoteles.
 */
@ExtendWith(MockitoExtension.class)
class ViajeAdminHotelTest {

    @Mock
    private ViajeRepository viajeRepository;
    @Mock
    private TaxistaRepository taxistaRepository;
    @Mock
    private CalificacionRepository calificacionRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private BCryptPasswordEncoder passwordEncoder;
    @Mock
    private EmailService emailService;
    @Mock
    private HotelRepository hotelRepository;

    private ViajeService viajeService;

    @BeforeEach
    void setUp() {
        TaxistaService taxistaService = new TaxistaService(taxistaRepository, calificacionRepository, viajeRepository,
                usuarioRepository, passwordEncoder, emailService);
        viajeService = new ViajeService(viajeRepository, taxistaRepository, taxistaService);
        viajeService.setHotelRepository(hotelRepository);
    }

    private static Hotel hotel(long id, String nombre) {
        Hotel h = new Hotel();
        h.setId(id);
        h.setNombre(nombre);
        return h;
    }

    private static Viaje viaje(long id, Long hotelId, String hotelNombre, EstadoViaje estado) {
        Viaje v = new Viaje();
        v.setId(id);
        v.setCodigoReserva("HG-" + id);
        v.setPasajero("Pasajero " + id);
        v.setHotelId(hotelId);
        v.setHotelNombre(hotelNombre);
        v.setHotelDireccion("Calle 1");
        v.setOrigenLatitud(-13.51);
        v.setOrigenLongitud(-71.97);
        v.setAeropuerto("CUZ");
        v.setEstado(estado);
        v.setCodigoQr("TX-QR" + id);
        return v;
    }

    @Test
    void listarParaHotel_DevuelveSoloLosDeSuHotelYRechazaOtroHotel() {
        when(hotelRepository.findById(1L)).thenReturn(Optional.of(hotel(1L, "Kuntur Wasi Boutique")));
        when(viajeRepository.findDeHotelOrderByFechaSolicitudDesc(1L, "Kuntur Wasi Boutique"))
                .thenReturn(List.of(
                        viaje(10L, 1L, "Kuntur Wasi Boutique", EstadoViaje.SOLICITADO),
                        viaje(11L, null, "Kuntur Wasi Boutique", EstadoViaje.FINALIZADO)
                ));

        assertEquals(2, viajeService.listarParaHotel(1L, null, null).size());
        assertEquals(1, viajeService.listarParaHotel(1L, EstadoViaje.SOLICITADO, 1L).size());
        assertThrows(ForbiddenException.class, () -> viajeService.listarParaHotel(1L, null, 2L));
        assertThrows(ForbiddenException.class, () -> viajeService.listarParaHotel(null, null, null));
    }

    @Test
    void verificarAccesoHotel_PermiteSuHotelPorIdOPorNombreYRechazaAjeno() {
        when(viajeRepository.findById(10L)).thenReturn(Optional.of(viaje(10L, 1L, "Kuntur Wasi Boutique", EstadoViaje.EN_CAMINO)));
        assertDoesNotThrow(() -> viajeService.verificarAccesoHotel(10L, 1L));
        assertThrows(ForbiddenException.class, () -> viajeService.verificarAccesoHotel(10L, 2L));

        // Respaldo por nombre cuando el registro antiguo no tenía hotel_id
        when(viajeRepository.findById(11L)).thenReturn(Optional.of(viaje(11L, null, "Kuntur Wasi Boutique", EstadoViaje.SOLICITADO)));
        when(hotelRepository.findById(1L)).thenReturn(Optional.of(hotel(1L, "Kuntur Wasi Boutique")));
        assertDoesNotThrow(() -> viajeService.verificarAccesoHotel(11L, 1L));
    }

    @Test
    void solicitar_AsociaHotelIdPorNombreCuandoNoVieneEnElRequest() {
        when(viajeRepository.findByCodigoReservaAndEstadoIn(any(), any())).thenReturn(java.util.List.of());
        when(viajeRepository.existsByCodigoQr(any())).thenReturn(false);
        when(hotelRepository.findByNombreIgnoreCase("Kuntur Wasi Boutique"))
                .thenReturn(Optional.of(hotel(1L, "Kuntur Wasi Boutique")));
        when(viajeRepository.save(any(Viaje.class))).thenAnswer(inv -> {
            Viaje v = inv.getArgument(0);
            v.setId(50L);
            return v;
        });

        SolicitarViajeRequest req = new SolicitarViajeRequest();
        req.setCodigoReserva("HG-500");
        req.setPasajero("Ana");
        req.setHotelNombre("Kuntur Wasi Boutique");
        req.setHotelDireccion("Calle Palacio 123");
        req.setOrigenLatitud(-13.5147);
        req.setOrigenLongitud(-71.9754);
        req.setAeropuerto("CUZ");

        ViajeResponse res = viajeService.solicitar(req, "uid-ana");
        assertEquals(1L, res.getHotelId());
        assertEquals("Kuntur Wasi Boutique", res.getHotelNombre());
    }
}
