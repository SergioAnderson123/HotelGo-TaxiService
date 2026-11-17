package com.hotelgo.taxiservice.hotel;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HotelRepository extends JpaRepository<Hotel, Long> {
    List<Hotel> findAllByOrderByNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);

    Optional<Hotel> findByNombreIgnoreCase(String nombre);

    Optional<Hotel> findByCorreoIgnoreCase(String correo);
}