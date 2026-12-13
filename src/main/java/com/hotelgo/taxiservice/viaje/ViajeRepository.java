package com.hotelgo.taxiservice.viaje;

import com.hotelgo.taxiservice.taxista.Taxista;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface ViajeRepository extends JpaRepository<Viaje, Long> {

    List<Viaje> findAllByOrderByFechaSolicitudDesc();

    List<Viaje> findByEstadoOrderByFechaSolicitudAsc(EstadoViaje estado);

    List<Viaje> findByConductorIdOrderByFechaSolicitudDesc(Long taxistaId);

    List<Viaje> findByClienteUidOrderByFechaSolicitudDesc(String clienteUid);

    List<Viaje> findByHotelIdOrderByFechaSolicitudDesc(Long hotelId);

    /**
     * Servicios de un hotel aliado, tanto los que ya guardan {@code hotel_id} como los anteriores que solo tienen
     * {@code hotel_nombre}.
     */
    @Query("""
            select v from Viaje v
             where v.hotelId = :hotelId
                or (v.hotelId is null and lower(v.hotelNombre) = lower(:hotelNombre))
             order by v.fechaSolicitud desc
            """)
    List<Viaje> findDeHotelOrderByFechaSolicitudDesc(@Param("hotelId") Long hotelId,
                                                     @Param("hotelNombre") String hotelNombre);

    /** Servicio terminado de un huesped: valida que solo califique viajes que realmente hizo. */
    java.util.Optional<Viaje> findFirstByCodigoReservaAndClienteUidAndEstado(String codigoReserva, String clienteUid, EstadoViaje estado);

    boolean existsByConductorIdAndEstadoIn(Long taxistaId, Collection<EstadoViaje> estados);

    boolean existsByCodigoReservaAndEstadoIn(String codigoReserva, Collection<EstadoViaje> estados);

    boolean existsByCodigoQr(String codigoQr);

    List<Viaje> findByCodigoReservaAndEstadoIn(String codigoReserva, Collection<EstadoViaje> estados);

    List<Viaje> findByCodigoReservaAndClienteUidAndEstado(String codigoReserva, String clienteUid, EstadoViaje estado);

    long countByHotelNombre(String hotelNombre);

    @Query("""
            select count(v) from Viaje v
             where v.hotelId = :hotelId
                or (v.hotelId is null and lower(v.hotelNombre) = lower(:hotelNombre))
            """)
    long countDeHotel(@Param("hotelId") Long hotelId, @Param("hotelNombre") String hotelNombre);

    /** Ids de taxistas ocupados en un servicio (para excluirlos de "disponibles"). */
    @Query("select distinct v.conductor.id from Viaje v where v.estado in :estados")
    List<Long> findConductoresConEstado(@Param("estados") Collection<EstadoViaje> estados);

    /** Ids de los servicios que siguen SOLICITADOS desde antes del limite (nadie los acepto). */
    @Query("select v.id from Viaje v where v.estado = :solicitado and v.fechaSolicitud < :limite")
    List<Long> idsSolicitadosAnterioresA(@Param("limite") LocalDateTime limite,
                                         @Param("solicitado") EstadoViaje solicitado);

    /** Cancela solo si sigue SOLICITADO (si un taxista lo acepto justo ahora, no se toca). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Viaje v
               set v.estado = :cancelado, v.fechaFinalizacion = :fecha
             where v.id = :id and v.estado = :solicitado
            """)
    int cancelarSiSigueSolicitado(@Param("id") Long id,
                                  @Param("fecha") LocalDateTime fecha,
                                  @Param("cancelado") EstadoViaje cancelado,
                                  @Param("solicitado") EstadoViaje solicitado);

    /**
     * Asigna el servicio solo si sigue SOLICITADO. Es una única sentencia UPDATE, así que
     * si dos taxistas aceptan a la vez solo uno la afecta (devuelve 1) y el otro recibe 0.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Viaje v
               set v.conductor = :taxista, v.estado = :asignado, v.fechaAsignacion = :fecha
             where v.id = :id and v.estado = :solicitado
            """)
    int asignarSiSigueSolicitado(@Param("id") Long id,
                                 @Param("taxista") Taxista taxista,
                                 @Param("fecha") LocalDateTime fecha,
                                 @Param("asignado") EstadoViaje asignado,
                                 @Param("solicitado") EstadoViaje solicitado);
}
