package org.egov.infra.mdms.repository.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.infra.mdms.model.SchemaDefinition;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PGobject;

import java.sql.ResultSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SchemaDefinitionRowMapperTest {

  private final SchemaDefinitionRowMapper mapper = new SchemaDefinitionRowMapper(new ObjectMapper());

  @Test
  void extractData_mapsDefinitionJson() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    PGobject pg = new PGobject();
    pg.setValue("{\"type\":\"object\"}");
    when(rs.getObject("definition")).thenReturn(pg);
    when(rs.getString("id")).thenReturn("1");
    when(rs.getString("tenantid")).thenReturn("pg");
    when(rs.getString("code")).thenReturn("c");
    when(rs.getString("description")).thenReturn("d");
    when(rs.getBoolean("isactive")).thenReturn(true);
    when(rs.getString("createdby")).thenReturn("c");
    when(rs.getLong("createdtime")).thenReturn(1L);
    when(rs.getString("lastmodifiedby")).thenReturn("m");
    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);

    List<SchemaDefinition> definitions = mapper.extractData(rs);

    assertThat(definitions).hasSize(1);
    assertThat(definitions.get(0).getDefinition()).isNotNull();
  }

  @Test
  void extractData_invalidDefinitionJson_throws() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    PGobject pg = new PGobject();
    pg.setValue("{");
    when(rs.getObject("definition")).thenReturn(pg);
    when(rs.getString("id")).thenReturn("1");
    when(rs.getString("tenantid")).thenReturn("pg");
    when(rs.getString("code")).thenReturn("c");
    when(rs.getString("description")).thenReturn("d");
    when(rs.getBoolean("isactive")).thenReturn(true);
    when(rs.getString("createdby")).thenReturn("c");
    when(rs.getLong("createdtime")).thenReturn(1L);
    when(rs.getString("lastmodifiedby")).thenReturn("m");
    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);

    assertThatThrownBy(() -> mapper.extractData(rs))
        .isInstanceOf(CustomException.class);
  }

  @Test
  void extractData_withoutDefinition_skipsJson() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    when(rs.getObject("definition")).thenReturn(null);
    when(rs.getString("id")).thenReturn("1");
    when(rs.getString("tenantid")).thenReturn("pg");
    when(rs.getString("code")).thenReturn("c");
    when(rs.getString("description")).thenReturn("d");
    when(rs.getBoolean("isactive")).thenReturn(true);
    when(rs.getString("createdby")).thenReturn("c");
    when(rs.getLong("createdtime")).thenReturn(1L);
    when(rs.getString("lastmodifiedby")).thenReturn("m");
    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);

    List<SchemaDefinition> definitions = mapper.extractData(rs);

    assertThat(definitions.get(0).getDefinition()).isNull();
  }
}