package com.hotelgo.taxiservice.taxista;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Calificación que un cliente deja al taxista al finalizar un servicio.
 * La valoración promedio del taxista se calcula a partir de estos registros.
 */
@Entity
@Table(name = "calificaciones")
@Getter
@Setter
@NoArgsConstructor
public class Calificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "taxista_id")
    private Taxista taxista;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer puntuacion;

    private String comentario;

    /** id de la reserva/cliente en la app móvil que originó el servicio. */
    private String referenciaServicio;

    private LocalDateTime fecha = LocalDateTime.now();
}
