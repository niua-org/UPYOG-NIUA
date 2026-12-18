package org.egov.access.persistence.repository.rowmapper;

import org.egov.access.domain.model.Action;
import org.egov.access.domain.model.ActionValidation;
import org.egov.access.domain.model.Role;
import org.egov.access.web.contract.action.Module;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.sql.ResultSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RowMapperCoverageTest {

    @Mock
    private ResultSet resultSet;

    @Test
    public void mapsModuleRow() throws Exception {
        when(resultSet.getLong("id")).thenReturn(1L);
        when(resultSet.getString("code")).thenReturn("PGR");
        when(resultSet.getString("name")).thenReturn("PGR");
        when(resultSet.getString("displayname")).thenReturn("PGR");
        when(resultSet.getString("parentmodule")).thenReturn("");
        when(resultSet.getBoolean("enabled")).thenReturn(true);

        Module module = new ModuleSearchRowMapper().mapRow(resultSet, 0);
        assertThat(module.getCode()).isEqualTo("PGR");
    }

    @Test
    public void mapsActionRow() throws Exception {
        when(resultSet.getLong("a_id")).thenReturn(2L);
        when(resultSet.getString("a_name")).thenReturn("n");
        when(resultSet.getString("a_displayname")).thenReturn("d");
        when(resultSet.getString("a_url")).thenReturn("/u");
        when(resultSet.getString("a_servicecode")).thenReturn("s");
        when(resultSet.getString("a_queryparams")).thenReturn("q");
        when(resultSet.getString("a_parentmodule")).thenReturn("p");
        when(resultSet.getInt("a_ordernumber")).thenReturn(1);
        when(resultSet.getBoolean("a_enabled")).thenReturn(false);
        when(resultSet.getLong("a_createdby")).thenReturn(1L);
        when(resultSet.getDate("a_createddate")).thenReturn(new java.sql.Date(System.currentTimeMillis()));
        when(resultSet.getLong("a_lastmodifiedby")).thenReturn(1L);
        when(resultSet.getDate("a_lastmodifieddate")).thenReturn(new java.sql.Date(System.currentTimeMillis()));
        when(resultSet.getString("ra_tenantId")).thenReturn("pb");

        Action action = new ActionRowMapper().mapRow(resultSet, 0);
        assertThat(action.getId()).isEqualTo(2L);
    }

    @Test
    public void mapsRoleRow() throws Exception {
        when(resultSet.getString("r_name")).thenReturn("Citizen");
        when(resultSet.getString("r_code")).thenReturn("CITIZEN");
        when(resultSet.getString("r_description")).thenReturn("d");

        Role role = new RoleRowMapper().mapRow(resultSet, 0);
        assertThat(role.getCode()).isEqualTo("CITIZEN");
    }

    @Test
    public void mapsActionValidationRow() throws Exception {
        when(resultSet.getBoolean("exists")).thenReturn(true);
        ActionValidation validation = new ActionValidationRowMapper().mapRow(resultSet, 0);
        assertThat(validation.isAllowed()).isTrue();
    }
}