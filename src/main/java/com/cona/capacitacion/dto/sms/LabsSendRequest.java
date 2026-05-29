package com.cona.capacitacion.dto.sms;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY;
import lombok.Data;

@Data
@JsonInclude(NON_EMPTY) // <- NO manda null ni "" ni listas vacías
public class LabsSendRequest {
	private String message;
	private String tpoa;
	private List<Recipient> recipient;

	private Integer test;
	private String subid;
	private String label;
	private String ackurl;

	private String scheduled; // si es null o "", NO se envía
	private Integer shortlink;

	@JsonProperty("long")
	private Integer lonG;

	private Integer ucs2;
	private Integer nofilter;

	@Data
	public static class Recipient {
		private String msisdn;

		public Recipient(String msisdn) {
			this.msisdn = msisdn;
		}
	}
}