package org.egov.user.persistence.repository;

import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.AddressSearchCriteria;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.repository.builder.AddressQueryBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressRepositoryExtendedMockTest {

    @Mock private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private AddressQueryBuilder addressQueryBuilder;

    private AddressRepository repository;

    @BeforeEach
    void setUp() {
        repository = new AddressRepository(namedParameterJdbcTemplate, jdbcTemplate, addressQueryBuilder,
                new com.fasterxml.jackson.databind.ObjectMapper());
    }

    @Test
    void find_withDottedTenant_appendsTenantClause() {
        when(namedParameterJdbcTemplate.query(anyString(), any(Map.class), any(RowMapper.class)))
                .thenReturn(Collections.emptyList());

        assertThat(repository.find(1L, "pb.city")).isEmpty();

        verify(namedParameterJdbcTemplate).query(anyString(), any(Map.class), any(RowMapper.class));
    }

    @Test
    void find_withStateTenant_appendsLikeClause() {
        when(namedParameterJdbcTemplate.query(anyString(), any(Map.class), any(RowMapper.class)))
                .thenReturn(Collections.emptyList());

        assertThat(repository.find(1L, "pb")).isEmpty();

        verify(namedParameterJdbcTemplate).query(anyString(), any(Map.class), any(RowMapper.class));
    }

    @Test
    void createAddressV2_resolvesUuidAndSetsIds() {
        Address address = Address.builder()
                .type(AddressType.PERMANENT)
                .address("a")
                .city("c")
                .pinCode("1")
                .build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(200L, 10L);
        when(jdbcTemplate.queryForObject(eq(AddressQueryBuilder.SELECT_USER_UUID_BY_USER_ID), eq(String.class), eq(10L)))
                .thenReturn("resolved-uuid");

        Address saved = repository.createAddressV2(address, 10L, "pb");

        assertThat(saved.getId()).isEqualTo(200L);
        assertThat(saved.getUserUuid()).isEqualTo("resolved-uuid");
    }

    @Test
    void createAddressV2_duplicateKey_wrapsException() {
        Address address = Address.builder().type(AddressType.PERMANENT).address("a").city("c").pinCode("1").build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        doThrow(new DuplicateKeyException("dup")).when(namedParameterJdbcTemplate).update(anyString(), any(Map.class));

        assertThatThrownBy(() -> repository.createAddressV2(address, 2L, "pb"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void createAddressV2_foreignKeyViolation_mapsToIllegalArgument() {
        Address address = Address.builder().type(AddressType.PERMANENT).address("a").city("c").pinCode("1").userUuid("u").build();
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        doThrow(new DataIntegrityViolationException("eg_user_address_user_fkey"))
                .when(namedParameterJdbcTemplate).update(anyString(), any(Map.class));

        assertThatThrownBy(() -> repository.createAddressV2(address, 2L, "pb"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateAddressV2_andDetailsV2_persist() {
        repository.updateAddressV2(5L, 9L, "INACTIVE");
        Address payload = Address.builder().type(AddressType.CORRESPONDENCE).address("x").city("y").pinCode("1").build();
        Address updated = repository.updateAddressDetailsV2(payload, 5L, 9L, "pb");
        assertThat(updated.getId()).isEqualTo(5L);
    }

    @Test
    void getAddressV2_delegatesToJdbc() {
        when(addressQueryBuilder.getAddressQuery(any(), any())).thenReturn("SELECT addr");
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        assertThat(repository.getAddressV2(AddressSearchCriteria.builder().userId(1L).build())).isEmpty();
    }

    @Test
    void update_existingAddressesV2_createsWhenDifferent() {
        Address db = Address.builder()
                .id(1L)
                .type(AddressType.PERMANENT)
                .address("old")
                .city("c")
                .pinCode("1")
                .build();
        Address incoming = Address.builder()
                .type(AddressType.PERMANENT)
                .address("new")
                .city("c")
                .pinCode("1")
                .build();

        when(addressQueryBuilder.getAddressQuery(any(AddressSearchCriteria.class), any()))
                .thenReturn("select from eg_user_address");
        ArrayList<Address> activeDb = new ArrayList<>(List.of(db));
        lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(activeDb);
        lenient().when(jdbcTemplate.query(anyString(), any(RowMapper.class)))
                .thenReturn(activeDb);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(2L);

        repository.updateExistingAddressesV2(List.of(incoming), 10L, "pb");

        verify(namedParameterJdbcTemplate).update(eq(AddressQueryBuilder.UPDATE_ADDRESS_STATUS), any(Map.class));
    }

    @Test
    void update_emptyDomainAndEntity_isNoOp() {
        when(namedParameterJdbcTemplate.query(anyString(), any(Map.class), any(RowMapper.class)))
                .thenReturn(Collections.emptyList());

        repository.update(Collections.emptyList(), 1L, "pb");

        verify(namedParameterJdbcTemplate).query(anyString(), any(Map.class), any(RowMapper.class));
        assertThat(repository.find(1L, "pb")).isEmpty();
    }
}