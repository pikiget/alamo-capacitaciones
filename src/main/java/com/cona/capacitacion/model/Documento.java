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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_documento")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString(exclude = {"persona", "tipoDocumento"})
public class Documento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_documento")
    @EqualsAndHashCode.Include
    private Integer idDocumento;

    // Relación con PERSONA
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_persona", nullable = false)
    private Persona persona;

    // Relación con TipoDocumento
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_tipo_documento")
    private TipoDocumento tipoDocumento;

    @NotBlank
    @Size(max = 300)
    @Column(name = "archivo_path", nullable = false, length = 300)
    private String archivoPath;

    
    @Column(name = "estado_revision", nullable = false, length = 15)
    private String estadoRevision;
    
    @Column(name = "fecha_vencimiento", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime fechaVencimiento;
    
    @Column(name = "observacion", nullable = true, length = 255)
    private String observacion;
    
    
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;

    @Column(name = "user_create", nullable = true)
    private Integer userCreate;

    @Column(name = "user_update", nullable = true)
    private Integer userUpdate;

    @PrePersist
    public void prePersistDefaults() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
        if (estadoRevision == null) estadoRevision = "SUBIDO";
    }
}
