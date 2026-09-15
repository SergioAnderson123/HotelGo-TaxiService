package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.taxista.Taxista;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "viajes")
@Getter
@Setter
public class Viaje {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "taxista_id", nullable = false)
    private Taxista conductor;

    @Column(nullable = false)
    private String pasajero;

    @Column(nullable = false)
    private String origen;

    @Column(nullable = false)
    private String destino;

    @Column(nullable = false)
    private Double distanciaKm;

    @Column(nullable = false)
    private Integer duracionMinutos;

    @Column(nullable = false)
    private BigDecimal tarifa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoViaje estado;
}
