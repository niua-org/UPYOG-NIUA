package org.egov.user.persistence.repository;

import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.repository.builder.AddressQueryBuilder;
import org.egov.user.repository.rowmapper.AddressRowMapperV2;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressRepositoryMockTest {

    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private AddressQueryBuilder addressQueryBuilder;

    private AddressRepository repository;

    @BeforeEach
    void setUp() {
        repository = new AddressRepository(namedParameterJdbcTemplate, jdbcTemplate, addressQueryBuilder,
                new com.fasterxml.jackson.databind.ObjectMapper());
    }

    @Test
    void create_assignsSequenceAndPersists() {
        Address address = Address.builder()
                .type(AddressType.PERMANENT)
                .address("Street 1")
                .city("City")
                .pinCode("123456")
                .userId(99L)
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(1000L);

        Address created = repository.create(address, 1L, "pb");

        verify(namedParameterJdbcTemplate).update(eq(AddressRepository.INSERT_ADDRESS_BYUSERID), any(Map.class));
        assertThat(created).isSameAs(address);
    }

    @Test
    void find_delegatesQuery() {
        when(namedParameterJdbcTemplate.query(anyString(), any(Map.class), any(org.springframework.jdbc.core.RowMapper.class)))
                .thenReturn(Collections.emptyList());

        List<Address> addresses = repository.find(1L, "pb");

        assertThat(addresses).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void createAddressV2_serializesAdditionalInfo() {
        Address address = Address.builder()
                .type(AddressType.PERMANENT)
                .address("Street 1")
                .city("City")
                .pinCode("123456")
                .userUuid("user-uuid-1")
                .additionalInfo(Map.of("floor", "2nd", "verified", true))
                .build();
        when(jdbcTemplate.queryForObject(eq(AddressQueryBuilder.SELECT_NEXT_SEQUENCE), eq(Long.class))).thenReturn(1001L);

        repository.createAddressV2(address, 1L, "pb");

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(namedParameterJdbcTemplate).update(eq(AddressQueryBuilder.INSERT_ADDRESS_BYUSERID_V2), captor.capture());
        String serialized = (String) captor.getValue().get("additional_info");
        assertThat(serialized).contains("\"floor\":\"2nd\"").contains("\"verified\":true");
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateAddressDetailsV2_serializesAdditionalInfo() {
        Address address = Address.builder()
                .type(AddressType.CORRESPONDENCE)
                .address("Street 2")
                .city("City")
                .pinCode("123456")
                .additionalInfo(Map.of("landmarkNote", "Near park"))
                .build();

        repository.updateAddressDetailsV2(address, 2001L, 1L, "pb");

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(namedParameterJdbcTemplate).update(eq(AddressQueryBuilder.UPDATE_ADDRESS_BY_ID_V2), captor.capture());
        String serialized = (String) captor.getValue().get("additional_info");
        assertThat(serialized).isEqualTo("{\"landmarkNote\":\"Near park\"}");
    }

    @Test
    void addressRowMapperV2_deserializesAdditionalInfo() throws Exception {
        ResultSet rs = org.mockito.Mockito.mock(ResultSet.class, org.mockito.Mockito.withSettings().lenient());
        ResultSetMetaData rsmd = org.mockito.Mockito.mock(ResultSetMetaData.class, org.mockito.Mockito.withSettings().lenient());
        when(rs.getMetaData()).thenReturn(rsmd);
        when(rsmd.getColumnCount()).thenReturn(1);
        when(rsmd.getColumnLabel(1)).thenReturn("additional_info");
        when(rs.getLong("id")).thenReturn(10L);
        when(rs.getString("type")).thenReturn("PERMANENT");
        when(rs.getLong("userid")).thenReturn(1L);
        when(rs.getString("additional_info")).thenReturn("{\"zone\":\"North\"}");

        Address mapped = new AddressRowMapperV2().mapRow(rs, 0);

        assertThat(mapped).isNotNull();
        assertThat(mapped.getAdditionalInfo()).isInstanceOf(Map.class);
        assertThat((Map<String, Object>) mapped.getAdditionalInfo()).containsEntry("zone", "North");
    }

    @Test
    void createAddressV2_whenAdditionalInfoNotSerializable_throwsCustomException() {
        Object unserializable = new Object() {
            @SuppressWarnings("unused")
            public Object getSelf() {
                return this;
            }
        };
        Address address = Address.builder()
                .type(AddressType.PERMANENT)
                .address("Street 1")
                .city("City")
                .pinCode("123456")
                .userUuid("user-uuid-1")
                .additionalInfo(unserializable)
                .build();
        when(jdbcTemplate.queryForObject(eq(AddressQueryBuilder.SELECT_NEXT_SEQUENCE), eq(Long.class))).thenReturn(1002L);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> repository.createAddressV2(address, 1L, "pb"))
                .isInstanceOf(org.egov.tracer.model.CustomException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_ADDITIONAL_INFO");
    }
}
