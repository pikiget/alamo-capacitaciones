package com.cona.capacitacion.model;

import java.time.LocalDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "tb_usuario")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@ToString

public class Usuario {

	@Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario")
    @EqualsAndHashCode.Include
	private Integer idUsuario;
	
    @NotBlank
    @Email
    @Size(max = 150)
    @Column(name = "correo", nullable = true, length = 150)
    private String correo;
    
    @NotBlank
    @Size(max = 255)
    @Column(name = "contra", nullable = false, length = 255)
    private String contra;
    
    
    public enum Rol { CLIENTE, ADMIN }
    
    @Enumerated(EnumType.STRING)
    @Column(name = "rol", nullable = false)
    private Rol rol;
    
    public enum Estado { ACTIVO, INACTIVO }

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false)
    private Estado estado;
    
    
    
    // NUEVO - Para guardar ID de moodle
    @Column(name = "moodle_user_id", nullable = true)
    private Integer moodleUserId;
    
    
    @Column(name = "date_create", columnDefinition = "DATETIME", nullable = false)
    private LocalDateTime dateCreate;
    
    @Column(name = "date_update", columnDefinition = "DATETIME", nullable = true)
    private LocalDateTime dateUpdate;
    
    @Column(name = "user_create", nullable = true)
    private String userCreate;
    
    @Column(name = "user_update", nullable = true)
    private String userUpdate;
    
    
    @Column(name="password_confirmada", nullable=false)
    private Boolean passwordConfirmada = Boolean.FALSE;

    @Column(name="acepta_riesgo_password", nullable=true)
    private Boolean aceptaRiesgoPassword;

    @Column(name="password_temporal", nullable=false)
    private Boolean passwordTemporal = Boolean.TRUE; // DNI por defecto

    @Column(name="fecha_confirmacion_password", columnDefinition="DATETIME", nullable=true)
    private LocalDateTime fechaConfirmacionPassword;
    
    
    @Column(name = "username", nullable = false, length = 50)
    private String username;
    
    
    // Relación con PERSONA
    @OneToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "id_persona", nullable = true)
    private Persona persona;
    
    
    @PrePersist
    public void prePersistDefaults() {
        if (rol == null) rol = Rol.CLIENTE;
        if (estado == null) estado = Estado.ACTIVO;
        if (dateCreate == null) dateCreate = LocalDateTime.now();
    }
	
}
