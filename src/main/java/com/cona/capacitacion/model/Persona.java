package com.cona.capacitacion.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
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
@Table(name = "tb_persona")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"provincia", "cargo"})
public class Persona {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_persona")
    @EqualsAndHashCode.Include
    private Integer idPersona;

    @Size(min = 8, max = 8)
    @Pattern(regexp = "\\d{8}", message = "El DNI debe tener 8 dígitos numéricos")
    @Column(name = "dni", nullable = false, columnDefinition = "CHAR(8)")
    private String dni;

    @Size(max = 150)
    @Column(name = "nombres", nullable = true, length = 150)
    private String nombres;

    @Size(max = 100)
    @Column(name = "apellidos", nullable = true, length = 100)
    private String apellidos;

    @Size(max = 30)
    @Column(name = "telefono", nullable = true, length = 50)
    private String telefono;

    @Size(max = 10)
    @Column(name = "sexo", nullable = true, length = 10)
    private String sexo;

    
    @Column(name = "fecha_nacimiento", columnDefinition = "DATE", nullable = true)
    private LocalDate fechaNacimiento;
    
    @Column(name = "estado_civil", nullable = true, length = 30)
    private String estadoCivil;
    
    @Column(name = "direccion", nullable = true, length = 200)
    private String direccion;
    
    @Column(name = "nivel_educativo", nullable = true, length = 60)
    private String nivelEducativo;
    
    
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_provincia", nullable = true)
    private Provincia provincia;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_distrito", nullable = true)
    private Distrito distrito;
    
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_cargo", nullable = true)
    private Cargo cargo;

    @Column(name = "es_aportante", nullable = false)
    private Boolean esAportante;

    @Column(name = "envio_boleta_pago", nullable = true)
    private Boolean envioBoleta = Boolean.FALSE;

    @Column(name = "estado_identidad", nullable = false, length = 20)
    private String estadoIdentidad;
    
    @Column(name = "foto_perfil_path", nullable = true, length = 300)
    private String fotoPerfil;

    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;
    
    @OneToOne(mappedBy = "persona", fetch = FetchType.LAZY)
    private Usuario usuario;
    
    
    @PrePersist
    public void prePersistDefaults() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
        if (envioBoleta == null) envioBoleta = Boolean.FALSE;
        if (estadoIdentidad == null) estadoIdentidad = "OK";
    }
}
