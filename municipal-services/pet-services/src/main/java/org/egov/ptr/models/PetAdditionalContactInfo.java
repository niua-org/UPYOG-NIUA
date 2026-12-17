package org.egov.ptr.models;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PetAdditionalContactInfo {

	@JsonProperty("id")
	private String id;

	@JsonProperty("emailId")
	private String emailId;

	@JsonProperty("alternateMobileNo")
	private String alternateMobileNo;
}
