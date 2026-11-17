package com.hotelgo.taxiservice.fotos;

import java.util.Map;

/** Acceso al almacenamiento de fotos (S3 detras de la Lambda procesar-foto). */
public interface FotoGateway {

    /**
     * Pide una subida directa a S3: devuelve {url, fields, key, publicUrl, thumbUrl, maxBytes}. El cliente envia el
     * archivo por POST multipart a {@code url} con esos {@code fields}; la Lambda lo procesa y lo publica en publicUrl.
     */
    Map<String, Object> presign(String uid, String tipo, String contentType);

    /** Procesa y publica una foto que llega en base64 (migracion de las que estaban en MySQL). */
    Map<String, Object> subir(String uid, String tipo, String dataUrl);

    boolean disponible();
}
