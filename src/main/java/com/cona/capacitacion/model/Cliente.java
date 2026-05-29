package com.cona.capacitacion.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(
        name = "tb_cliente"
)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"usuario", "provincia", "cargo"})
public class Cliente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_cliente")
    @EqualsAndHashCode.Include
    private Integer idCliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_usuario", nullable = true)
    private Usuario usuario;

    @Size(max = 150)
    @Column(name = "nombres", nullable = true, length = 150)
    private String nombres;

    @Size(max = 100)
    @Column(name = "apellidos", nullable = true, length = 100)
    private String apellidos;

    @Size(min = 8, max = 8)
    @Pattern(regexp = "\\d{8}", message = "El DNI debe tener 8 dígitos numéricos")
    @Column(name = "dni", nullable = true, columnDefinition = "CHAR(8)")
    private String dni;

    @Size(max = 255)
    @Column(name = "telefono", nullable = true, length = 255)
    private String telefono;

    @Size(max = 10)
    @Column(name = "sexo", nullable = true, length = 10)
    private String sexo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_provincia", nullable = false)
    private Provincia provincia;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_cargo", nullable = false)
    private Cargo cargo;

    // es_aportante TINYINT(1) NOT NULL
    @Column(name = "es_aportante", nullable = false)
    private Boolean esAportante;

    // envio_boleta_pago TINYINT(1) NULL DEFAULT 0
    @Column(name = "envio_boleta_pago", nullable = true)
    private Boolean envioBoleta = Boolean.FALSE;

    // date_create DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;

    // date_update DATETIME NULL
    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;

    // user_create VARCHAR(20) NULL
    @Column(name = "user_create", nullable = true, length = 20)
    private String userCreate;

    // user_update VARCHAR(20) NULL
    @Column(name = "user_update", nullable = true, length = 20)
    private String userUpdate;

    
    // Relación con PERSONA
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_persona", nullable = true)
    private Persona persona;
    
    
    @PrePersist
    public void prePersistDefaults() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
        if (envioBoleta == null) envioBoleta = Boolean.FALSE;
    }
}
