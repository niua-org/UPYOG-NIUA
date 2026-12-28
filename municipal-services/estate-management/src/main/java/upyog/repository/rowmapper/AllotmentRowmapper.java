package upyog.repository.rowmapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.models.AuditDetails;
import org.postgresql.util.PGobject;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;
import upyog.web.models.Allotment;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Maps {@link ResultSet} rows from {@code ug_em_allotment_details} into {@link Allotment} summary objects.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class AllotmentRowmapper implements ResultSetExtractor<List<Allotment>> {

    private final ObjectMapper objectMapper;

    /**
     * Extracts database query result rows into a list of {@link Allotment} instances.
     *
     * @param rs the JDBC result set
     * @return list of mapped allotments
     * @throws SQLException if a column lookup fails
     */
    @Override
    public List<Allotment> extractData(ResultSet rs) throws SQLException {
        List<Allotment> allotments = new ArrayList<>();

        while (rs.next()) {
            Allotment allotment = new Allotment();

            allotment.setAllotmentId(rs.getString("allotment_id"));
            allotment.setAllotmentNo(rs.getString("allotment_no"));
            allotment.setDueDate(getLocalDate(rs, "due_date"));
            allotment.setAssetNo(rs.getString("estate_no"));
            allotment.setTenantId(rs.getString("tenant_id"));
            allotment.setUserUuid(rs.getString("user_uuid"));
            allotment.setAlloteeName(rs.getString("allotee_name"));
            allotment.setMobileNo(rs.getString("mobile_number"));
            allotment.setAlternateMobileNo(rs.getString("alternate_contact_no"));
            allotment.setEmailId(rs.getString("email_id"));
            allotment.setAgreementStartDate(getLocalDate(rs, "agreement_start_date"));
            allotment.setAgreementEndDate(getLocalDate(rs, "agreement_end_date"));
            allotment.setAdvancePaymentDate(getLocalDate(rs, "advance_payment_date"));
            allotment.setAllotmentDate(getLocalDate(rs, "allotment_date"));
            allotment.setDuration(rs.getInt("duration"));
            allotment.setRentRate(getBigDecimal(rs, "rate"));
            allotment.setMonthlyRent(getBigDecimal(rs, "monthly_rent"));
            allotment.setAdvancePayment(getBigDecimal(rs, "advance_payment"));
            allotment.setEofficeFileNo(rs.getString("eoffice_file_no"));
            allotment.setAssetReferenceNo(rs.getString("asset_reference_no"));
            allotment.setPropertyType(rs.getString("property_type"));
            allotment.setCitizenRequestLetter(rs.getString("citizen_request_letter"));
            allotment.setAllotmentLetter(rs.getString("allotment_letter"));
            allotment.setSignedDeed(rs.getString("signed_deed"));
            allotment.setBillingCycle(rs.getString("billing_cycle"));
            allotment.setStatus(rs.getString("status"));
            allotment.setAdditionalDetails(getAdditionalDetails(rs, "additional_details"));

            AuditDetails auditDetails = AuditDetails.builder()
                    .createdBy(rs.getString("createdby"))
                    .createdTime(rs.getLong("createdtime"))
                    .lastModifiedBy(rs.getString("lastmodifiedby"))
                    .lastModifiedTime(rs.getLong("lastmodifiedtime"))
                    .build();
            allotment.setAuditDetails(auditDetails);

            allotments.add(allotment);
        }

        return allotments;
    }

    /**
     * Reads a nullable {@link BigDecimal} column from the current result-set row.
     */
    private BigDecimal getBigDecimal(ResultSet rs, String columnName) throws SQLException {
        BigDecimal value = rs.getBigDecimal(columnName);
        return rs.wasNull() ? null : value;
    }

    /**
     * Reads a nullable SQL {@link Date} column and converts it to {@link LocalDate}.
     */
    private LocalDate getLocalDate(ResultSet rs, String columnName) throws SQLException {
        Date date = rs.getDate(columnName);
        return date != null ? date.toLocalDate() : null;
    }

    /**
     * Parses {@code additional_details} from either a PostgreSQL {@link PGobject} or a raw JSON string (e.g. H2).
     */
    private Object getAdditionalDetails(ResultSet rs, String columnName) throws SQLException {
        try {
            Object raw = rs.getObject(columnName);
            if (raw instanceof PGobject pgObject) {
                String json = pgObject.getValue();
                if (json != null && !json.isEmpty()) {
                    return objectMapper.readValue(json, JsonNode.class);
                }
            } else if (raw instanceof String json && !json.isEmpty()) {
                return objectMapper.readValue(json, JsonNode.class);
            }
        } catch (IOException e) {
            log.error("Error parsing additional details: {}", e.getMessage());
        }
        return null;
    }
}
