package com.hotelgo.taxiservice.push;

/** Puerto de salida de las notificaciones push. Nunca debe lanzar excepciones: un fallo de push no rompe un viaje. */
public interface PushSender {

    void enviar(PushMensaje mensaje);
}
