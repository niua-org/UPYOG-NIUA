package org.egov.user.repository.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.enums.AddressType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

/**
 * RowMapper implementation for mapping SQL {@link ResultSet} rows to V2 {@link Address} domain models,
 * checking column availability dynamically for backward-compatible schema queries.
 */
@Slf4j
@Component
public class AddressRowMapperV2 implements RowMapper<Address> {

    private final ObjectMapper objectMapper;

    /**
     * Default constructor initializing a fallback {@link ObjectMapper} for standalone instantiation.
     */
    public AddressRowMapperV2() {
        this(new ObjectMapper());
    }

    /**
     * Constructs an {@link AddressRowMapperV2} with the provided {@link ObjectMapper}.
     *
     * @param objectMapper Jackson mapper used to deserialize JSONB {@code additional_info}
     */
    @Autowired
    public AddressRowMapperV2(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    /**
     * Maps the current row of the {@link ResultSet} to an {@link Address} domain instance.
     *
     * @param rs     the database result set
     * @param rowNum current row index
     * @return mapped {@link Address} object
     * @throws SQLException if a SQL exception occurs during column extraction
     */
    @Override
    public Address mapRow(final ResultSet rs, final int rowNum) throws SQLException {

        final Address address = Address.builder().id(rs.getLong("id")).addressType(rs.getString("type")).address(rs.getString("address"))
                .city(rs.getString("city")).pinCode(rs.getString("pincode")).userId(rs.getLong("userid")).tenantId(rs.getString("tenantid"))
                .address2(rs.getString("address2")).houseNumber(rs.getString("houseNumber")).houseName(rs.getString("houseName"))
                .streetName(rs.getString("streetName")).landmark(rs.getString("landmark")).locality(rs.getString("locality")).build();

        for (AddressType addressType : AddressType.values()) {
            if (addressType.toString().equals(rs.getString("type"))) {
                address.setType(addressType);
            }
        }

        if (hasColumn(rs, "ward")) {
            address.setWard(rs.getString("ward"));
        }

        if (hasColumn(rs, "user_uuid")) {
            address.setUserUuid(rs.getString("user_uuid"));
        }

        if (hasColumn(rs, "version")) {
            long ver = rs.getLong("version");
            if (!rs.wasNull()) address.setVersion(ver);
        }

        if (hasColumn(rs, "latitude")) {
            double lat = rs.getDouble("latitude");
            if (!rs.wasNull()) address.setLatitude(lat);
        }

        if (hasColumn(rs, "longitude")) {
            double lon = rs.getDouble("longitude");
            if (!rs.wasNull()) address.setLongitude(lon);
        }

        if (hasColumn(rs, "filestore_id")) {
            address.setFilestoreId(rs.getString("filestore_id"));
        }

        if (hasColumn(rs, "status")) {
            String status = rs.getString("status");
            if (status != null) address.setStatus(status.toLowerCase());
        }

        if (hasColumn(rs, "createdby")) {
            long createdBy = rs.getLong("createdby");
            if (!rs.wasNull()) address.setCreatedBy(createdBy);
        }

        if (hasColumn(rs, "createddate")) {
            address.setCreatedDate(rs.getTimestamp("createddate"));
        }

        // Deserialize extensible JSONB metadata if present in the result set
        if (hasColumn(rs, "additional_info")) {
            address.setAdditionalInfo(deserializeJson(rs.getString("additional_info")));
        }

        return address;
    }

    /**
     * Deserializes a raw JSON string from a JSONB database column into an arbitrary object hierarchy.
     *
     * @param json raw JSON string
     * @return deserialized {@link Object}, or {@code null} if blank or invalid JSON
     */
    private Object deserializeJson(String json) {
        if (StringUtils.isBlank(json)) return null;
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            log.warn("[ADDRESS-ROW-MAPPER] Could not deserialize additional_info: {}", e.getMessage());
            return null;
        }
    }

    private boolean hasColumn(ResultSet rs, String columnName) throws SQLException {
        ResultSetMetaData rsmd = rs.getMetaData();
        int columns = rsmd.getColumnCount();
        for (int x = 1; x <= columns; x++) {
            if (columnName.equalsIgnoreCase(rsmd.getColumnLabel(x)) || columnName.equalsIgnoreCase(rsmd.getColumnName(x))) {
                return true;
            }
        }
        return false;
    }
}


