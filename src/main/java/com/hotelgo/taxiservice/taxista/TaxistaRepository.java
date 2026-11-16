package com.hotelgo.taxiservice.taxista;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TaxistaRepository extends JpaRepository<Taxista, Long> {

    List<Taxista> findByEstado(EstadoTaxista estado);

    Optional<Taxista> findByFirebaseUid(String firebaseUid);

    Optional<Taxista> findByCorreoElectronico(String correoElectronico);

    Optional<Taxista> findByCorreoElectronicoIgnoreCase(String correoElectronico);

    Optional<Taxista> findByNumeroDocumento(String numeroDocumento);

    Optional<Taxista> findByPlacaAuto(String placaAuto);
}
