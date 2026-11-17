package com.hotelgo.taxiservice.push;

import java.util.List;
import java.util.Map;

/**
 * Notificación a enviar. Viaja como mensaje de DATOS (no "notification") para que la app siempre decida
 * cómo mostrarla, con su canal y su pantalla de destino, esté en primer plano o no.
 */
public record PushMensaje(List<String> tokens, String titulo, String cuerpo, Map<String, String> datos) {
}
