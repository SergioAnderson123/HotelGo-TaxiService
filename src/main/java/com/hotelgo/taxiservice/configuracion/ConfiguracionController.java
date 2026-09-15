package com.hotelgo.taxiservice.configuracion;

import com.hotelgo.taxiservice.configuracion.dto.ConfiguracionDto;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/configuracion")
@RequiredArgsConstructor
public class ConfiguracionController {

    private final ConfiguracionRepository configuracionRepository;

    @PostConstruct
    public void initDefaultConfig() {
        if (configuracionRepository.count() == 0) {
            Configuracion config = new Configuracion();
            config.setTarifaBase(new BigDecimal("5.00"));
            config.setCostoPorKilometro(new BigDecimal("2.50"));
            config.setCostoPorMinuto(new BigDecimal("0.80"));
            config.setTarifaMinima(new BigDecimal("10.00"));
            config.setRecargoNocturnoPorcentaje(30);
            config.setComisionPlataformaPorcentaje(15);
            config.setZonaCuscoCentro(true);
            config.setZonaValleSagrado(true);
            config.setZonaAeropuerto(true);
            config.setAlertasCorreo(true);
            config.setAlertasSms(true);
            config.setNotificacionesPush(true);
            configuracionRepository.save(config);
        }
    }

    @GetMapping
    public ResponseEntity<ConfiguracionDto> getConfiguracion() {
        List<Configuracion> configs = configuracionRepository.findAll();
        if (configs.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(mapToDto(configs.get(0)));
    }

    @PutMapping
    public ResponseEntity<ConfiguracionDto> updateConfiguracion(@RequestBody ConfiguracionDto dto) {
        List<Configuracion> configs = configuracionRepository.findAll();
        if (configs.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Configuracion config = configs.get(0);
        
        config.setTarifaBase(dto.getTarifaBase());
        config.setCostoPorKilometro(dto.getCostoPorKilometro());
        config.setCostoPorMinuto(dto.getCostoPorMinuto());
        config.setTarifaMinima(dto.getTarifaMinima());
        config.setRecargoNocturnoPorcentaje(dto.getRecargoNocturnoPorcentaje());
        config.setComisionPlataformaPorcentaje(dto.getComisionPlataformaPorcentaje());
        config.setZonaCuscoCentro(dto.getZonaCuscoCentro());
        config.setZonaValleSagrado(dto.getZonaValleSagrado());
        config.setZonaAeropuerto(dto.getZonaAeropuerto());
        config.setAlertasCorreo(dto.getAlertasCorreo());
        config.setAlertasSms(dto.getAlertasSms());
        config.setNotificacionesPush(dto.getNotificacionesPush());
        
        Configuracion updated = configuracionRepository.save(config);
        return ResponseEntity.ok(mapToDto(updated));
    }

    private ConfiguracionDto mapToDto(Configuracion config) {
        ConfiguracionDto dto = new ConfiguracionDto();
        dto.setId(config.getId());
        dto.setTarifaBase(config.getTarifaBase());
        dto.setCostoPorKilometro(config.getCostoPorKilometro());
        dto.setCostoPorMinuto(config.getCostoPorMinuto());
        dto.setTarifaMinima(config.getTarifaMinima());
        dto.setRecargoNocturnoPorcentaje(config.getRecargoNocturnoPorcentaje());
        dto.setComisionPlataformaPorcentaje(config.getComisionPlataformaPorcentaje());
        dto.setZonaCuscoCentro(config.getZonaCuscoCentro());
        dto.setZonaValleSagrado(config.getZonaValleSagrado());
        dto.setZonaAeropuerto(config.getZonaAeropuerto());
        dto.setAlertasCorreo(config.getAlertasCorreo());
        dto.setAlertasSms(config.getAlertasSms());
        dto.setNotificacionesPush(config.getNotificacionesPush());
        return dto;
    }
}
