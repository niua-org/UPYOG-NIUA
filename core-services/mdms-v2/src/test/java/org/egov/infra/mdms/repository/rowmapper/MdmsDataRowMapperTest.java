package org.egov.infra.mdms.repository.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.minidev.json.JSONArray;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PGobject;

import java.sql.ResultSet;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MdmsDataRowMapperTest {

  private final MdmsDataRowMapper mapper = new MdmsDataRowMapper(new ObjectMapper());

  @Test
  void extractData_groupsRowsByTenantAndSchema() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    PGobject pg = new PGobject();
    pg.setType("jsonb");
    pg.setValue("{\"code\":\"A\"}");
    when(rs.getObject("data")).thenReturn(pg);
    when(rs.getString("schemacode")).thenReturn("schema.a");
    when(rs.getString("tenantid")).thenReturn("pg");

    Map<String, Map<String, JSONArray>> grouped = mapper.extractData(rs);

    assertThat(grouped).containsKey("pg");
    assertThat(grouped.get("pg").get("schema.a")).hasSize(1);
  }

  @Test
  void extractData_mergesSecondTenantIntoMap() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, true, false);
    PGobject pg = new PGobject();
    pg.setValue("{\"code\":\"A\"}");
    when(rs.getObject("data")).thenReturn(pg);
    when(rs.getString("schemacode")).thenReturn("schema.a", "schema.b");
    when(rs.getString("tenantid")).thenReturn("pg", "other");

    Map<String, Map<String, JSONArray>> grouped = mapper.extractData(rs);

    assertThat(grouped).containsKeys("pg", "other");
  }

  @Test
  void extractData_skipsNullDataColumn() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    when(rs.getObject("data")).thenReturn(null);
    when(rs.getString("schemacode")).thenReturn("schema.a");
    when(rs.getString("tenantid")).thenReturn("pg");

    Map<String, Map<String, JSONArray>> grouped = mapper.extractData(rs);

    assertThat(grouped.get("pg").get("schema.a")).hasSize(1);
  }

  @Test
  void extractData_invalidJson_throws() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    PGobject pg = new PGobject();
    pg.setValue("{bad");
    when(rs.getObject("data")).thenReturn(pg);
    when(rs.getString("schemacode")).thenReturn("s");
    when(rs.getString("tenantid")).thenReturn("t");

    assertThatThrownBy(() -> mapper.extractData(rs))
        .isInstanceOf(CustomException.class);
  }
}