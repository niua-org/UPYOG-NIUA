package org.egov.ptr.models;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.util.List;

/** Search and pagination inputs for PET list and detail endpoints. */
@Data
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
public class PetApplicationSearchCriteria {

	@JsonProperty("tenantId")
	private String tenantId;

	@JsonProperty("status")
	private String status;

	@JsonProperty("ids")
	private List<String> ids;

	@JsonProperty("applicationNumber")
	private String applicationNumber;

	// filter based on multiple application numbers
	@JsonProperty("listOfApplicationNumbers")
	private List<String> listOfApplicationNumbers;

	@JsonProperty("mobileNumber")
	private String mobileNumber;

	@JsonProperty("fromDate")
	private String fromDate;

	@JsonProperty("toDate")
	private String toDate;

	@JsonProperty("petType")
	private String petType = null;

	@JsonProperty("breedType")
	private String breedType = null;

	@JsonProperty("validityDate")
	private Long validityDate = null;

	@JsonProperty("expireFlag")
	private Boolean expireFlag = null;

	@JsonProperty("applicationType")
	private String applicationType = null;

	@JsonProperty("offset")
	private Integer offset;

	@JsonProperty("limit")
	private Integer limit;

	/** Citizen uuids resolved from {@code mobileNumber}; set by the service and never read from the request. */
	@JsonIgnore
	private List<String> userUuids;

	/** Limits results to applications owned by this citizen, including legacy mobile matches. */
	@JsonIgnore
	private String citizenOwnerUuid;

	/** Authenticated citizen mobile for matching legacy rows without a user UUID. */
	@JsonIgnore
	private String citizenOwnerMobile;

	@JsonIgnore
	private boolean countCall;

	@JsonIgnore
	private boolean searchFiltersPrepared;

}