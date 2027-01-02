package org.egov.access.persistence.repository.rowmapper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.sql.ResultSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class ActionSearchRowMapperTest {

    @Mock
    private ResultSet resultSet;

    @Test
    public void mapsFirstServiceCodeBucket() throws Exception {
        stubRow("ESS", 1L);
        ActionSearchRowMapper mapper = new ActionSearchRowMapper();
        mapper.mapRow(resultSet, 0);
        assertThat(mapper.getActionMap().get("ESS")).hasSize(1);
    }

    @Test
    public void aggregatesActionsPerServiceCode() throws Exception {
        stubRow("PGR", 1L);
        ActionSearchRowMapper mapper = new ActionSearchRowMapper();
        mapper.mapRow(resultSet, 0);
        stubRow("PGR", 2L);
        mapper.mapRow(resultSet, 1);
        stubRow("PGR", 3L);
        mapper.mapRow(resultSet, 2);
        assertThat(mapper.getActionMap().get("PGR")).hasSize(3);
    }

    @Test
    public void mapsDistinctServiceCodes() throws Exception {
        ActionSearchRowMapper mapper = new ActionSearchRowMapper();
        stubRow("ESS", 1L);
        mapper.mapRow(resultSet, 0);
        stubRow("PGR", 2L);
        mapper.mapRow(resultSet, 1);
        assertThat(mapper.getActionMap()).containsKeys("ESS", "PGR");
    }

    private void stubRow(String serviceCode, long id) throws Exception {
        when(resultSet.getString("servicecode")).thenReturn(serviceCode);
        when(resultSet.getLong("id")).thenReturn(id);
        when(resultSet.getString("url")).thenReturn("/u");
        when(resultSet.getString("name")).thenReturn("n");
        when(resultSet.getString("displayname")).thenReturn("d");
        when(resultSet.getBoolean("enabled")).thenReturn(true);
        when(resultSet.getString("parentmodule")).thenReturn("p");
        when(resultSet.getString("queryparams")).thenReturn("q");
        when(resultSet.getInt("ordernumber")).thenReturn(1);
    }
}