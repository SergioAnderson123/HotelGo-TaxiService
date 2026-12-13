package com.hotelgo.taxiservice.push;

import com.hotelgo.taxiservice.taxista.Taxista;
import com.hotelgo.taxiservice.viaje.SentidoViaje;
import com.hotelgo.taxiservice.viaje.Viaje;
import com.hotelgo.taxiservice.viaje.ViajeRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Convierte los cambios de un servicio de taxi en notificaciones push:
 * pedido nuevo → taxistas habilitados; asignación, en camino, en traslado y finalización → el huésped;
 * cancelación → el taxista asignado (si lo hay); expiración (nadie lo aceptó) → el huésped.
 * Se ejecuta DESPUÉS de confirmar la transacción y en otro hilo, así que nunca retrasa ni rompe el viaje.
 */
@Component
public class NotificadorViajes {

    public enum Tipo { SOLICITADO, ASIGNADO, EN_CAMINO, EN_TRASLADO, FINALIZADO, CANCELADO, EXPIRADO }

    /** Evento que publica ViajeService cuando cambia un servicio. */
    public record ViajeEvento(Long viajeId, Tipo tipo) {
    }

    private final ViajeRepository viajeRepository;
    private final DispositivoRepository dispositivoRepository;
    private final PushSender pushSender;

    public NotificadorViajes(ViajeRepository viajeRepository, DispositivoRepository dispositivoRepository,
                             PushSender pushSender) {
        this.viajeRepository = viajeRepository;
        this.dispositivoRepository = dispositivoRepository;
        this.pushSender = pushSender;
    }

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void alCambiar(ViajeEvento evento) {
        try {
            viajeRepository.findById(evento.viajeId()).ifPresent(v -> notificar(v, evento.tipo()));
        } catch (Exception e) {
            // Un fallo de notificaciones jamás debe afectar al servicio de taxi
        }
    }

    void notificar(Viaje v, Tipo tipo) {
        switch (tipo) {
            case SOLICITADO -> enviar(dispositivoRepository.tokensDeTaxistasHabilitados(),
                    "Nuevo servicio de traslado",
                    v.getPasajero() + " • " + origen(v) + " → " + destino(v),
                    "NUEVO_VIAJE", v);
            case ASIGNADO -> enviar(tokensDelHuesped(v),
                    "Taxista asignado",
                    nombreConductor(v) + " (placa " + placa(v) + ") irá a " + origen(v),
                    "TAXI_ASIGNADO", v);
            case EN_CAMINO -> enviar(tokensDelHuesped(v),
                    "Tu taxista va en camino",
                    nombreConductor(v) + " se dirige a " + origen(v),
                    "TAXI_EN_CAMINO", v);
            case EN_TRASLADO -> enviar(tokensDelHuesped(v),
                    "En ruta a tu destino",
                    "Tu traslado a " + destino(v) + " ya comenzó",
                    "TAXI_EN_TRASLADO", v);
            case FINALIZADO -> enviar(tokensDelHuesped(v),
                    "Llegaste a tu destino",
                    "Califica a " + nombreConductor(v) + " para ayudarnos a mejorar",
                    "TAXI_FINALIZADO", v);
            case CANCELADO -> enviar(tokensDelConductor(v),
                    "Servicio cancelado",
                    "El huésped canceló el servicio de " + v.getHotelNombre(),
                    "TAXI_CANCELADO", v);
            case EXPIRADO -> enviar(tokensDelHuesped(v),
                    "No encontramos un taxista",
                    "Ningún taxista aceptó tu servicio a " + destino(v) + ". Puedes volver a solicitarlo.",
                    "TAXI_EXPIRADO", v);
        }
    }

    private void enviar(List<String> tokens, String titulo, String cuerpo, String tipo, Viaje v) {
        if (tokens == null || tokens.isEmpty()) return;
        Map<String, String> datos = new LinkedHashMap<>();
        datos.put("type", tipo);
        datos.put("viajeId", String.valueOf(v.getId()));
        datos.put("codigoReserva", v.getCodigoReserva());
        datos.put("estado", v.getEstado().name());
        pushSender.enviar(new PushMensaje(tokens, titulo, cuerpo, datos));
    }

    private List<String> tokensDelHuesped(Viaje v) {
        return v.getClienteUid() == null ? List.of() : dispositivoRepository.tokensDeUsuario(v.getClienteUid());
    }

    private List<String> tokensDelConductor(Viaje v) {
        Taxista t = v.getConductor();
        return t == null || t.getFirebaseUid() == null ? List.of() : dispositivoRepository.tokensDeUsuario(t.getFirebaseUid());
    }

    private static String nombreConductor(Viaje v) {
        Taxista t = v.getConductor();
        return t == null ? "Tu taxista" : (t.getNombres() + " " + t.getApellidos()).trim();
    }

    private static boolean esIda(Viaje v) {
        return v.sentidoEfectivo() == SentidoViaje.AEROPUERTO_HOTEL;
    }

    private static String origen(Viaje v) {
        return esIda(v) ? v.getAeropuerto() : v.getHotelNombre();
    }

    private static String destino(Viaje v) {
        return esIda(v) ? v.getHotelNombre() : v.getAeropuerto();
    }

    private static String placa(Viaje v) {
        Taxista t = v.getConductor();
        return t == null || t.getPlacaAuto() == null ? "—" : t.getPlacaAuto();
    }
}
