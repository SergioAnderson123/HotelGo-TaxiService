package com.hotelgo.taxiservice.configuracion.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ConfiguracionDto {
    private Long id;
    private BigDecimal tarifaBase;
    private BigDecimal costoPorKilometro;
    private BigDecimal costoPorMinuto;
    private BigDecimal tarifaMinima;
    private Integer recargoNocturnoPorcentaje;
    private Integer comisionPlataformaPorcentaje;
    private Boolean zonaCuscoCentro;
    private Boolean zonaValleSagrado;
    private Boolean zonaAeropuerto;
    private Boolean alertasCorreo;
    private Boolean alertasSms;
    private Boolean notificacionesPush;
}
