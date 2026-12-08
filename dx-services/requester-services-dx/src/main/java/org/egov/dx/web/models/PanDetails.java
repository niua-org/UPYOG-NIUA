package org.egov.dx.web.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Verified PAN entity details returned to UPYOG callers.
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ToString
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PanDetails {

    /**
     * Unmasked PAN.
     */
    @JsonProperty("pan")
    private String pan;

    /**
     * Safely masked PAN for telemetry and UI display (e.g., "ABCDE****F").
     */
    @JsonProperty("maskedPan")
    private String maskedPan;

    /**
     * Registered full name on the PAN card.
     */
    @JsonProperty("fullName")
    private String fullName;

    /**
     * Entity category resolved from PAN (e.g. "Individual", "Company").
     */
    @JsonProperty("category")
    private String category;

    /**
     * Official PAN status from ITD (e.g. "Existing and Valid", "Inoperative").
     */
    @JsonProperty("panStatus")
    private String panStatus;

    /**
     * Date of birth or incorporation on PAN record.
     */
    @JsonProperty("dob")
    private String dob;

    /**
     * Gender recorded on PAN.
     */
    @JsonProperty("gender")
    private String gender;

    /**
     * Aadhaar seeding status flag ("Y", "N", "NA").
     */
    @JsonProperty("aadhaarSeedingStatus")
    private String aadhaarSeedingStatus;

    /**
     * Boolean indicator whether applicant full name matched ITD records.
     */
    @JsonProperty("nameMatch")
    private Boolean nameMatch;

    /**
     * Boolean indicator whether applicant date of birth matched ITD records.
     */
    @JsonProperty("dobMatch")
    private Boolean dobMatch;
}
