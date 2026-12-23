package org.egov.pg.repository;

import org.egov.pg.models.Refund;
import org.junit.Test;
import org.postgresql.util.PGobject;

import java.sql.ResultSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class RefundTransactionRowMapperTest {

    private final RefundTransactionRowMapper rowMapper = new RefundTransactionRowMapper();

    @Test
    public void mapRowMapsCoreFieldsTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);

        Refund refund = rowMapper.mapRow(rs, 0);
        assertEquals("RF-1", refund.getRefundId());
        assertEquals("TXN-1", refund.getOriginalTxnId());
        assertEquals(Refund.RefundStatusEnum.SUCCESS, refund.getStatus());
        assertEquals("pb", refund.getTenantId());
    }

    @Test
    public void mapRowDeserializesAdditionalDetailsTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubColumns(rs);
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue("{\"note\":\"meta\"}");
        when(rs.getObject("additional_details")).thenReturn(pgObject);

        Refund refund = rowMapper.mapRow(rs, 0);
        assertNotNull(refund.getAdditionalDetails());
    }

    @Test(expected = org.egov.tracer.model.CustomException.class)
    public void mapRowInvalidAdditionalDetailsJsonTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubColumns(rs);
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue("not-json");
        when(rs.getObject("additional_details")).thenReturn(pgObject);
        rowMapper.mapRow(rs, 0);
    }

    private void stubColumns(ResultSet rs) throws Exception {
        when(rs.getString("created_by")).thenReturn("system");
        when(rs.getLong("created_time")).thenReturn(1L);
        when(rs.getString("last_updated_by")).thenReturn("system");
        when(rs.getLong("last_updated_time")).thenReturn(2L);
        when(rs.getString("id")).thenReturn("id-1");
        when(rs.getString("refund_id")).thenReturn("RF-1");
        when(rs.getString("original_txn_id")).thenReturn("TXN-1");
        when(rs.getString("service_code")).thenReturn("PG_REFUND");
        when(rs.getString("original_amount")).thenReturn("100");
        when(rs.getString("refund_amount")).thenReturn("100");
        when(rs.getString("gateway_txn_id")).thenReturn("GW-1");
        when(rs.getString("gateway")).thenReturn("NTTDATA");
        when(rs.getString("status")).thenReturn("SUCCESS");
        when(rs.getString("tenant_id")).thenReturn("pb");
        when(rs.getString("gateway_status_code")).thenReturn("OTS0000");
        when(rs.getString("gateway_status_msg")).thenReturn("OK");
    }
}