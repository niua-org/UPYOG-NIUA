package org.upyog.rs.web.models.waterTanker; // NOSONAR java:S120 - package name kept to preserve imports/API

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.NotNull;

import org.springframework.validation.annotation.Validated;
import org.upyog.rs.util.RequestServiceUtil;
import org.upyog.rs.validator.CreateApplicationGroup;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.upyog.rs.web.models.Address;
import org.upyog.rs.web.models.ApplicantDetail;
import org.upyog.rs.web.models.AuditDetails;
import org.upyog.rs.web.models.Workflow;

/**
 * Details for new booking of advertisement
 */
@Schema(description = "Details for new booking of Water Tanker")
@Validated
@jakarta.annotation.Generated(value = "org.egov.codegen.SpringBootCodegen", date = "2024-04-19T11:17:29.419+05:30")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
@SuppressWarnings("java:S120")
public class WaterTankerBookingDetail {

	@JsonProperty("bookingId")
	private String bookingId;

	private String bookingNo;

	@NotBlank
	private String tankerType;

	@NotBlank
	private String waterType;

	@NotNull
	private int tankerQuantity;

	@NotNull
	private int waterQuantity;

	@NotBlank
	private String description;

	
	private String applicantUuid;

	@JsonFormat(pattern = RequestServiceUtil.DATE_FORMAT)
	@NotNull
	private LocalDate deliveryDate;

	@JsonFormat(pattern = "HH:mm")
	@NotNull
	private LocalTime deliveryTime;

	private String extraCharge;

	private String vendorId;

	private String vehicleId;

	private String driverId;

	private String vehicleType;

	private String vehicleCapacity;

	private Long paymentDate;

	private Long applicationDate;
	
	private String bookingCreatedBy;  // Created by Citizen or Employee

	@NotBlank(groups = CreateApplicationGroup.class)
	private String tenantId;

	private String addressDetailId;

	@JsonProperty("bookingStatus")
	@NotBlank
	private String bookingStatus;

	private String receiptNo;

	private String permissionLetterFilestoreId;

	private String paymentReceiptFilestoreId;

	private String mobileNumber;

	private String localityCode;

	@Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$", message = "userUuid must be a valid UUID")
	private String userUuid;

	@Positive
	private Long addressId;

	@Pattern(regexp = "^[6-9]\\d{9}$", message = "alternateMobileNo must be a valid 10-digit mobile number")
	private String alternateMobileNo;

	private Object additionalInfo;

	@Valid
	private ApplicantDetail applicantDetail;

	@Valid
	private Address address;

	@Valid
	@NotNull
	private Workflow workflow;

	private AuditDetails auditDetails;

}
