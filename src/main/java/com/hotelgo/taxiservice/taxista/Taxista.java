package com.hotelgo.taxiservice.taxista;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "taxistas")
@Getter
@Setter
@NoArgsConstructor
public class Taxista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identificador único (UID) generado por Firebase Authentication al registrarse. */
    @Column(name = "firebase_uid", unique = true, length = 128)
    private String firebaseUid;

    @NotBlank
    private String nombres;

    @NotBlank
    private String apellidos;

    @NotNull
    @Enumerated(EnumType.STRING)
    private TipoDocumento tipoDocumento;

    @NotBlank
    @Column(unique = true)
    private String numeroDocumento;

    @NotNull
    private LocalDate fechaNacimiento;

    @NotBlank
    @Email
    @Column(unique = true)
    private String correoElectronico;

    @Column(name = "password_hash")
    private String passwordHash;

    @NotBlank
    private String telefono;

    @NotBlank
    private String domicilio;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String fotoUrl;

    @NotBlank
    @Column(unique = true)
    private String placaAuto;

    @Column(length = 60)
    private String marcaAuto;

    @Column(length = 60)
    private String modeloAuto;

    @Column(length = 40)
    private String colorAuto;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String fotoAutoUrl;

    // Lo que admite el vehículo. Null en los registros anteriores: 4 pasajeros, niños sí, mascotas y accesible no.
    private Integer capacidadPasajeros;
    private Boolean aceptaNinos;
    private Boolean aceptaMascotas;
    private Boolean vehiculoAccesible;

    @NotNull
    @Enumerated(EnumType.STRING)
    private EstadoTaxista estado = EstadoTaxista.PENDIENTE;

    private LocalDateTime fechaRegistro = LocalDateTime.now();

    public int capacidadEfectiva() {
        return capacidadPasajeros != null ? capacidadPasajeros : 4;
    }
}
