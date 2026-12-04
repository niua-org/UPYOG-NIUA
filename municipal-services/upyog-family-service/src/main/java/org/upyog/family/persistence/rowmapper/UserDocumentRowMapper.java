package org.upyog.family.persistence.rowmapper;

import com.fasterxml.jackson.databind.JsonNode;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.util.FamilyJsonConverter;
import org.upyog.family.web.contract.UserDocument;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Spring JDBC {@link RowMapper} mapping {@code ug_family_document} rows into {@link UserDocument} contracts.
 */
@Component
public class UserDocumentRowMapper implements RowMapper<UserDocument> {

    private final FamilyJsonConverter jsonConverter;

    /**
     * Constructs {@link UserDocumentRowMapper} with JSON converter for {@code additional_details}.
     *
     * @param jsonConverter JSON deserialization utility
     */
    @Autowired
    public UserDocumentRowMapper(FamilyJsonConverter jsonConverter) {
        this.jsonConverter = Objects.requireNonNull(jsonConverter, "jsonConverter must not be null");
    }

    /**
     * Maps a single row from {@code ug_family_document} into a {@link UserDocument} contract.
     *
     * @param rs     SQL result set positioned at the current row
     * @param rowNum zero-based row index
     * @return hydrated {@link UserDocument}
     * @throws SQLException if column retrieval fails
     */
    @Override
    public UserDocument mapRow(ResultSet rs, int rowNum) throws SQLException {
        Object parsedAdditional = jsonConverter.parseJson(rs.getString("additional_details"));
        JsonNode meta = parsedAdditional instanceof JsonNode node ? node : null;

        String userUuid = readText(meta, FamilyConstants.JSON_KEY_USER_UUID);
        Long userId = readLong(meta, FamilyConstants.JSON_KEY_USER_ID);
        String documentUid = readText(meta, FamilyConstants.JSON_KEY_DOCUMENT_UID);
        String fileName = readText(meta, FamilyConstants.JSON_KEY_FILE_NAME);
        Boolean isVerified = meta != null && meta.hasNonNull(FamilyConstants.JSON_KEY_IS_VERIFIED)
                ? meta.get(FamilyConstants.JSON_KEY_IS_VERIFIED).asBoolean()
                : null;

        return UserDocument.builder()
                .id(rs.getString("id"))
                .referenceId(rs.getString("owner_id"))
                .referenceType(rs.getString("owner_type"))
                .tenantId(rs.getString("tenant_id"))
                .documentType(rs.getString("document_type"))
                .filestoreId(rs.getString("filestore_id"))
                .active(rs.getObject("active") != null ? rs.getBoolean("active") : null)
                .additionalDetails(parsedAdditional)
                .userUuid(userUuid)
                .userId(userId)
                .documentUid(documentUid)
                .fileName(fileName)
                .isVerified(isVerified)
                .createdBy(rs.getString("created_by"))
                .createdTime(rs.getObject("created_time") != null ? rs.getLong("created_time") : null)
                .lastModifiedBy(rs.getString("last_modified_by"))
                .lastModifiedTime(rs.getObject("last_modified_time") != null ? rs.getLong("last_modified_time") : null)
                .build();
    }

    private String readText(JsonNode node, String fieldName) {
        if (node == null || !node.hasNonNull(fieldName)) {
            return null;
        }
        String value = node.get(fieldName).asText();
        return StringUtils.isNotBlank(value) ? value : null;
    }

    private Long readLong(JsonNode node, String fieldName) {
        if (node == null || !node.hasNonNull(fieldName)) {
            return null;
        }
        JsonNode field = node.get(fieldName);
        if (field.isIntegralNumber() && field.canConvertToLong()) {
            return field.asLong();
        }
        if (field.isTextual()) {
            String raw = field.asText().trim();
            if (raw.matches("^-?[0-9]+$")) {
                try {
                    return Long.parseLong(raw);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}
