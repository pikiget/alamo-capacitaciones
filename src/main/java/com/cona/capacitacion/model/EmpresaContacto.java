package com.cona.capacitacion.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "tb_empresa_contacto")
@Getter @Setter @NoArgsConstructor
public class EmpresaContacto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_contacto")
    private Integer idContacto;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_empresa", nullable = false)
    private Empresa empresa;

    @Column(name = "tipo_contacto", length = 30, nullable = false)
    private String tipoContacto;

    @Column(name = "subtipo_contacto", length = 50)
    private String subtipoContacto;

    @Column(name = "valor", length = 150, nullable = false)
    private String valor;

    @Column(name = "observacion", length = 255)
    private String observacion;

    @Column(name = "date_create", nullable = false)
    private LocalDateTime dateCreate;

    @Column(name = "date_update")
    private LocalDateTime dateUpdate;

    @Column(name = "user_create")
    private Integer userCreate;

    @Column(name = "user_update")
    private Integer userUpdate;

    @PrePersist
    public void prePersist() {
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }

    @PreUpdate
    public void preUpdate() {
        dateUpdate = LocalDateTime.now();
    }
}
