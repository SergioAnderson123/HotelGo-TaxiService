package com.hotelgo.taxiservice;

import com.hotelgo.taxiservice.common.ZonaHoraria;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class HotelGoTaxiServiceApplication {

	public static void main(String[] args) {
		// Se guarda en UTC siempre; las fechas se muestran en hora de Lima (ver ZonaHoraria)
		ZonaHoraria.fijarAlmacenamientoEnUtc();
		SpringApplication.run(HotelGoTaxiServiceApplication.class, args);
	}

}
