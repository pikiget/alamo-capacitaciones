package com.cona.capacitacion.model;

import java.io.Serializable;
import java.util.Objects;

public class GrupoResponsableId implements Serializable {
	private Integer idGrupo;
	private Integer idUsuarioAdmin;

	public GrupoResponsableId() {
	}

	public GrupoResponsableId(Integer idGrupo, Integer idUsuarioAdmin) {
		this.idGrupo = idGrupo;
		this.idUsuarioAdmin = idUsuarioAdmin;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o)
			return true;
		if (!(o instanceof GrupoResponsableId that))
			return false;
		return Objects.equals(idGrupo, that.idGrupo) && Objects.equals(idUsuarioAdmin, that.idUsuarioAdmin);
	}

	@Override
	public int hashCode() {
		return Objects.hash(idGrupo, idUsuarioAdmin);
	}
}