package com.cona.capacitacion.repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;

public interface IAdminUsuarioResumenProjection {
	
	Integer getIdUsuario();

	Integer getIdPersona();

	String getDni();

	String getNombres();

	String getApellidos();

	String getCorreo();

	String getTelefono();

	String getEstado();

	Integer getDocCount();

	Integer getTieneBoleta(); // 0/1

	String getBoletaEstado();

	Timestamp getUltimaActividad();
}
