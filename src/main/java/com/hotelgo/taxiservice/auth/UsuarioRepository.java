package com.hotelgo.taxiservice.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByCorreoIgnoreCase(String correo);

    Usuario findByCorreo(String correo);

    Optional<Usuario> findByTaxistaId(Long taxistaId);

    boolean existsByRol(Rol rol);

    java.util.List<Usuario> findByRolOrderByFechaCreacionDesc(Rol rol);

    java.util.List<Usuario> findByRolInOrderByFechaCreacionDesc(java.util.Collection<Rol> roles);

    long countByRolAndActivo(Rol rol, Boolean activo);
}
