package com.hotelgo.taxiservice.configuracion;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "configuracion")
@Getter
@Setter
public class Configuracion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Tarifas
    private BigDecimal tarifaBase;
    private BigDecimal costoPorKilometro;
    private BigDecimal costoPorMinuto;
    private BigDecimal tarifaMinima;
    private Integer recargoNocturnoPorcentaje;

    // Comisión
    private Integer comisionPlataformaPorcentaje;

    // Zonas de servicio (Simplificado para booleanos)
    private Boolean zonaCuscoCentro;
    private Boolean zonaValleSagrado;
    private Boolean zonaAeropuerto;

    // Alertas
    private Boolean alertasCorreo;
    private Boolean alertasSms;
    private Boolean notificacionesPush;
}
