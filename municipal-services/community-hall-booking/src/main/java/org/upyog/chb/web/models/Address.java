package org.upyog.chb.web.models;

import jakarta.validation.constraints.NotBlank;

import org.springframework.validation.annotation.Validated;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Representation of an address aligned with {@code egov-user} v2 address fields.
 */
@Schema(description = "Representation of an address.")
@Validated
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Address {

	private String addressId;

	private String houseNo;

	private String houseName;

	private String streetName;

	private String addressLine1;

	private String addressLine2;

	private String landmark;

	@NotBlank
	private String city;

	@NotBlank
	private String locality;

	private String ward;

	@NotBlank
	private String pincode;

	private Double latitude;

	private Double longitude;

	private String type;

	private String addressType;

	private String tenantId;

}
