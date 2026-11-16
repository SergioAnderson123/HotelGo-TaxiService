package com.hotelgo.taxiservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class HotelGoTaxiServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(HotelGoTaxiServiceApplication.class, args);
	}

}
