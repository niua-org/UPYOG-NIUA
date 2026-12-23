package org.egov.user.persistence.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleRepositoryMdmsMockTest {

    @Mock private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    @Mock private RestTemplate restTemplate;

    private RoleRepository roleRepository;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        roleRepository = new RoleRepository(namedParameterJdbcTemplate, restTemplate, objectMapper);
        roleRepository.setRoleFilter("[?(@.code IN ($code))]");
        roleRepository.setRoleMasterName("roles");
        roleRepository.setRoleModuleName("ACCESSCONTROL-ROLES");
        roleRepository.setHost("http://mdms");
        roleRepository.setPath("/v1/_search");
    }

    @Test
    void findByTenantIdAndCode_returnsFirstMatch() {
        Role role = Role.builder().code("CITIZEN").tenantId("pb").name("Citizen").build();
        when(namedParameterJdbcTemplate.query(anyString(), any(Map.class), any(org.springframework.jdbc.core.RowMapper.class)))
                .thenReturn(List.of(role));

        assertThat(roleRepository.findByTenantIdAndCode("pb", "CITIZEN")).isSameAs(role);
    }

    @Test
    void findByTenantIdAndCode_emptyList_returnsNull() {
        when(namedParameterJdbcTemplate.query(anyString(), any(Map.class), any(org.springframework.jdbc.core.RowMapper.class)))
                .thenReturn(Collections.emptyList());

        assertThat(roleRepository.findByTenantIdAndCode("pb", "NONE")).isNull();
    }

    @Test
    void findRolesByCode_parsesMdmsResponse() throws Exception {
        ArrayNode array = objectMapper.createArrayNode();
        array.add(objectMapper.readTree("{\"code\":\"CITIZEN\",\"name\":\"Citizen\",\"tenantId\":\"pb\"}"));
        JsonNode root = objectMapper.createObjectNode().set("roles", array);
        when(restTemplate.postForObject(anyString(), any(), eq(JsonNode.class))).thenReturn(root);

        Set<Role> roles = roleRepository.findRolesByCode(Set.of("CITIZEN"), "pb");

        assertThat(roles).hasSize(1);
        assertThat(roles.iterator().next().getCode()).isEqualTo("CITIZEN");
    }

    @Test
    void findRolesByCode_emptyMdmsArray_returnsEmptySet() {
        when(restTemplate.postForObject(anyString(), any(), eq(JsonNode.class)))
                .thenReturn(objectMapper.createArrayNode());

        assertThat(roleRepository.findRolesByCode(Set.of("CITIZEN"), "pb")).isEmpty();
    }
}