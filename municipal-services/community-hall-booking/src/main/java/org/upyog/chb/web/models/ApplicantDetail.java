package org.upyog.chb.web.models;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.validation.annotation.Validated;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Details of the community halls booking
 */
@Schema(description = "Details of the community halls booking")
@Validated
@jakarta.annotation.Generated(value = "org.egov.codegen.SpringBootCodegen", date = "2024-04-19T11:17:29.419+05:30")

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
public class ApplicantDetail   {
	
	private String applicantDetailId;
	
	private String bookingId;
	
	/**
	 * @deprecated Accepted on create so egov-user can be resolved. Not persisted on new bookings.
	 *             Search responses are filled from egov-user, with this column as a legacy fallback.
	 */
	@Deprecated
	@NotBlank(message = "CHB_BLANK_APPLICANT_NAME")
	@Size(max = 100, message = "COMMON_MAX_VALIDATION")
	private String applicantName;

	/**
	 * @deprecated Accepted on create so egov-user can be resolved. Not persisted on new bookings.
	 */
	@Deprecated
	@NotBlank
	@Size(min = 10, max = 10)
	private String applicantMobileNo;

	/** Module-specific contact number. Encrypted at rest. Not an egov-user field. */
	private String applicantAlternateMobileNo;

	/**
	 * @deprecated Accepted on create so egov-user can be resolved. Not persisted on new bookings.
	 */
	@Deprecated
	@NotBlank
	@Email
	private String applicantEmailId;
	
    @NotBlank
    @Size(min = 8, max = 18)
    private String accountNumber;

    @NotBlank
    private String ifscCode;

    @NotBlank
    private String bankName;

    @NotBlank
    private String bankBranchName;

    @NotBlank
    private String accountHolderName;
    
    private String refundType;
    
    private String refundStatus;
    
    private AuditDetails auditDetails;
    
}

