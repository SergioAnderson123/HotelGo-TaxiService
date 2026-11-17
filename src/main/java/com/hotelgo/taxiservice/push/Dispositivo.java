package com.hotelgo.taxiservice.push;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Dispositivo de un usuario de la app que puede recibir notificaciones push (token de Firebase Cloud Messaging).
 * Un usuario puede tener varios dispositivos; un token pertenece a un solo usuario a la vez.
 */
@Entity
@Table(name = "dispositivos", indexes = @Index(name = "idx_dispositivos_uid", columnList = "firebase_uid"))
@Getter
@Setter
public class Dispositivo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** UID de Firebase del dueño del dispositivo. */
    @Column(name = "firebase_uid", nullable = false, length = 128)
    private String firebaseUid;

    @Column(name = "fcm_token", nullable = false, unique = true, length = 512)
    private String fcmToken;

    @Column(length = 20)
    private String plataforma = "ANDROID";

    @Column(nullable = false)
    private LocalDateTime actualizado = LocalDateTime.now();
}
