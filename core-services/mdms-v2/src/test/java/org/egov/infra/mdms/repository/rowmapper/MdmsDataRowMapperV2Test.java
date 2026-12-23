package org.egov.infra.mdms.repository.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.infra.mdms.model.Mdms;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PGobject;

import java.sql.ResultSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MdmsDataRowMapperV2Test {

  private final MdmsDataRowMapperV2 mapper = new MdmsDataRowMapperV2(new ObjectMapper());

  @Test
  void extractData_mapsRowWithJsonData() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    PGobject pg = new PGobject();
    pg.setValue("{\"f\":1}");
    when(rs.getObject("data")).thenReturn(pg);
    stubMdmsColumns(rs, "1", true);

    List<Mdms> rows = mapper.extractData(rs);

    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).getData()).isNotNull();
  }

  @Test
  void extractData_mapsRowWithoutData() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    when(rs.getObject("data")).thenReturn(null);
    stubMdmsColumns(rs, "2", false);

    List<Mdms> rows = mapper.extractData(rs);

    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).getData()).isNull();
  }

  private static void stubMdmsColumns(ResultSet rs, String id, boolean active) throws Exception {
    when(rs.getString("id")).thenReturn(id);
    when(rs.getString("tenantid")).thenReturn("pg");
    when(rs.getString("uniqueidentifier")).thenReturn("u");
    when(rs.getString("schemacode")).thenReturn("s");
    when(rs.getBoolean("isactive")).thenReturn(active);
    when(rs.getString("createdby")).thenReturn("c");
    when(rs.getLong("createdtime")).thenReturn(1L);
    when(rs.getString("lastmodifiedby")).thenReturn("m");
    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);
  }

  @Test
  void extractData_invalidJson_throws() throws Exception {
    ResultSet rs = mock(ResultSet.class);
    when(rs.next()).thenReturn(true, false);
    PGobject pg = new PGobject();
    pg.setValue("{");
    when(rs.getObject("data")).thenReturn(pg);
    when(rs.getString("id")).thenReturn("1");
    when(rs.getString("tenantid")).thenReturn("pg");
    when(rs.getString("uniqueidentifier")).thenReturn("u");
    when(rs.getString("schemacode")).thenReturn("s");
    when(rs.getBoolean("isactive")).thenReturn(true);
    when(rs.getString("createdby")).thenReturn("c");
    when(rs.getLong("createdtime")).thenReturn(1L);
    when(rs.getString("lastmodifiedby")).thenReturn("m");
    when(rs.getLong("lastmodifiedtime")).thenReturn(2L);

    assertThatThrownBy(() -> mapper.extractData(rs))
        .isInstanceOf(CustomException.class);
  }
}