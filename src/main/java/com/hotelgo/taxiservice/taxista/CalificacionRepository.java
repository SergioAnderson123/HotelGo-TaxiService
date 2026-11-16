package com.hotelgo.taxiservice.taxista;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CalificacionRepository extends JpaRepository<Calificacion, Long> {

    List<Calificacion> findByTaxistaIdOrderByFechaDesc(Long taxistaId);

    boolean existsByReferenciaServicio(String referenciaServicio);

    @Query("select avg(c.puntuacion) from Calificacion c where c.taxista.id = :taxistaId")
    Double promedioPorTaxista(Long taxistaId);
}
