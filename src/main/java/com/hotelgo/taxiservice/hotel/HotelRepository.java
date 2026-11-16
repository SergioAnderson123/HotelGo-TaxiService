package com.hotelgo.taxiservice.hotel;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HotelRepository extends JpaRepository<Hotel, Long> {
    List<Hotel> findAllByOrderByNombreAsc();

    boolean existsByNombreIgnoreCase(String nombre);
}