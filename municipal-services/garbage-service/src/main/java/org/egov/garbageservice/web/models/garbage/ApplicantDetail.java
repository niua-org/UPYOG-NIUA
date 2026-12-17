package org.egov.garbageservice.web.models.garbage;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.egov.tracer.annotations.CustomSafeHtml;

@AllArgsConstructor
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
/**
 * Applicant person details from the payload structure (applicantDetails array).
 * Canonical person name field is {@code applicantName}.
 * Gender and relationShipType accept a plain string or an object with {@code code}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApplicantDetail {

    @CustomSafeHtml
    private String applicantName;

    @CustomSafeHtml
    private String mobileNumber;

    @CustomSafeHtml
    private String alternateNumber;

    @CustomSafeHtml
    private String gender;

    @CustomSafeHtml
    private String dateOfBirth;

    @CustomSafeHtml
    private String relationShipType;

    @CustomSafeHtml
    private String guardianName;

    @CustomSafeHtml
    private String emailId;

    @CustomSafeHtml
    private String permanentAddress;

    /** Request-only. When true, garbage-service updates the existing user from these details. */
    private Boolean updateUser;

    /** Request-only. When false, garbage-service does not create a user for a new mobile number. */
    private Boolean createUser;

    /** Accepts gender as a code object or as plain text. */
    @JsonProperty("gender")
    public void setGender(JsonNode node) {
        this.gender = extractCodeOrText(node);
    }

    /** Sets gender from a plain text value. */
    public void setGender(String gender) {
        this.gender = gender;
    }

    /** Accepts relationship as a code object or as plain text. */
    @JsonProperty("relationShipType")
    public void setRelationShipType(JsonNode node) {
        this.relationShipType = extractCodeOrText(node);
    }

    /** Sets relationship from a plain text value. */
    public void setRelationShipType(String relationShipType) {
        this.relationShipType = relationShipType;
    }

    private static String extractCodeOrText(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.has("code") && !node.get("code").isNull()) {
            return node.get("code").asText();
        }
        return null;
    }
}
