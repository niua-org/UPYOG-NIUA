package upyog.web.models;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * Applicant details associated with an estate allotment.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ToString(onlyExplicitlyIncluded = true)
public class ApplicantDetail {
    private String name;
    private String mobileNumber;
    private String alternateMobileNumber;
    private String emailId;
}
