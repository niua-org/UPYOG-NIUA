package org.egov.user.repository.rowmapper;

import org.egov.user.domain.model.Address;
import org.junit.jupiter.api.Test;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AddressRowMapperV2Test {

    private final AddressRowMapperV2 mapper = new AddressRowMapperV2();

    @Test
    void mapsAddressMetadata() throws SQLException {
        ResultSet rs = resultSet();
        when(rs.getString("additional_info")).thenReturn("{\"doorNo\":\"12\"}");

        Address address = mapper.mapRow(rs, 0);

        assertThat(address.getAdditionalInfo()).containsEntry("doorNo", "12");
    }

    @Test
    void rejectsInvalidAddressMetadata() throws SQLException {
        ResultSet rs = resultSet();
        when(rs.getString("additional_info")).thenReturn("invalid");

        assertThatThrownBy(() -> mapper.mapRow(rs, 0)).isInstanceOf(SQLException.class)
                .hasMessageContaining("eg_user_address.additional_info");
    }

    private ResultSet resultSet() throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        ResultSetMetaData metadata = mock(ResultSetMetaData.class);
        when(rs.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnCount()).thenReturn(1);
        when(metadata.getColumnLabel(1)).thenReturn("additional_info");
        return rs;
    }
}
