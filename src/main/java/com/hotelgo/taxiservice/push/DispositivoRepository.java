package com.hotelgo.taxiservice.push;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DispositivoRepository extends JpaRepository<Dispositivo, Long> {

    Optional<Dispositivo> findByFcmToken(String fcmToken);

    @Query("select d.fcmToken from Dispositivo d where d.firebaseUid = :uid")
    List<String> tokensDeUsuario(@Param("uid") String firebaseUid);

    /** Tokens de todos los taxistas HABILITADOS con la app instalada (reciben los pedidos nuevos). */
    @Query("""
            select d.fcmToken from Dispositivo d
             where d.firebaseUid in (select t.firebaseUid from Taxista t
                                      where t.estado = com.hotelgo.taxiservice.taxista.EstadoTaxista.HABILITADO
                                        and t.firebaseUid is not null)
            """)
    List<String> tokensDeTaxistasHabilitados();

    /** Borra tokens que FCM reportó como inválidos (app desinstalada o token vencido). */
    @Transactional
    @Modifying
    @Query("delete from Dispositivo d where d.fcmToken in :tokens")
    int eliminarTokens(@Param("tokens") Collection<String> tokens);

    /** Tokens que no se renuevan desde hace tiempo (la app los registra cada vez que se abre). */
    @Transactional
    @Modifying
    @Query("delete from Dispositivo d where d.actualizado < :limite")
    int eliminarAnterioresA(@Param("limite") java.time.LocalDateTime limite);

    @Transactional
    long deleteByFcmTokenAndFirebaseUid(String fcmToken, String firebaseUid);
}
