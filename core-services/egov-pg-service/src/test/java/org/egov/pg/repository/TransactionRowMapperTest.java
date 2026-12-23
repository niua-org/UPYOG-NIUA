package org.egov.pg.repository;

import org.egov.pg.models.Transaction;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;
import org.postgresql.util.PGobject;

import java.sql.ResultSet;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class TransactionRowMapperTest {

    private final TransactionRowMapper rowMapper = new TransactionRowMapper();

    @Test
    public void mapRowMapsCoreFields() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn(null);

        Transaction txn = rowMapper.mapRow(rs, 0);

        assertEquals("TXN1", txn.getTxnId());
        assertEquals("100", txn.getTxnAmount());
        assertEquals(Transaction.TxnStatusEnum.PENDING, txn.getTxnStatus());
        assertEquals("AXIS", txn.getGateway());
        assertEquals("pb", txn.getTenantId());
        assertEquals("user-1", txn.getUser().getUuid());
        assertNull(txn.getTaxAndPayments());
    }

    @Test
    public void mapRowDeserializesTaxAndPaymentsFromAdditionalDetails() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue("{\"taxAndPayments\":[{\"taxAmount\":100,\"amountPaid\":100}]}");
        when(rs.getObject("additional_details")).thenReturn(pgObject);

        Transaction txn = rowMapper.mapRow(rs, 0);

        assertEquals(1, txn.getTaxAndPayments().size());
        assertEquals(0, txn.getTaxAndPayments().get(0).getAmountPaid().compareTo(java.math.BigDecimal.valueOf(100)));
    }

    @Test
    public void mapRowAdditionalDetailsWithoutTaxAndPaymentsTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue("{\"note\":\"only-metadata\"}");
        when(rs.getObject("additional_details")).thenReturn(pgObject);

        Transaction txn = rowMapper.mapRow(rs, 0);
        assertNull(txn.getTaxAndPayments());
        assertNotNull(txn.getAdditionalDetails());
    }

    @Test
    public void mapRowAdditionalDetailsWithNullTaxAndPaymentsKeyTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue("{\"taxAndPayments\":null}");
        when(rs.getObject("additional_details")).thenReturn(pgObject);

        assertNull(rowMapper.mapRow(rs, 0).getTaxAndPayments());
    }

    @Test
    public void mapRowTxnResponseMissingPayDetailsNodeTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn("{\"payInstrument\":[{\"other\":1}]}");
        assertNull(rowMapper.mapRow(rs, 0).getAtomTxnId());
    }

    @Test
    public void mapRowTxnResponseWithoutAtomTxnIdTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn("{\"payInstrument\":[{\"payDetails\":{}}]}");
        assertNull(rowMapper.mapRow(rs, 0).getAtomTxnId());
    }

    @Test
    public void mapRowTxnResponseObjectPayInstrumentTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn("{\"payInstrument\":{}}");
        assertNull(rowMapper.mapRow(rs, 0).getAtomTxnId());
    }

    @Test
    public void mapRowTxnResponseWithoutPayInstrumentKeyTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn("{}");
        assertNull(rowMapper.mapRow(rs, 0).getAtomTxnId());
    }

    @Test
    public void mapRowTxnResponseEmptyPayInstrumentTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn("{\"payInstrument\":[]}");
        assertNull(rowMapper.mapRow(rs, 0).getAtomTxnId());
    }

    @Test
    public void mapRowParsesTxnResponseAtomTxnIdTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn(
                "{\"payInstrument\":[{\"payDetails\":{\"atomTxnId\":\"ATOM-99\"}}]}");

        Transaction txn = rowMapper.mapRow(rs, 0);
        assertEquals("ATOM-99", txn.getAtomTxnId());
    }

    @Test(expected = org.egov.tracer.model.CustomException.class)
    public void mapRowInvalidTxnResponseJsonTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        when(rs.getObject("additional_details")).thenReturn(null);
        when(rs.getObject("txn_response")).thenReturn("not-json");
        rowMapper.mapRow(rs, 0);
    }

    @Test(expected = org.egov.tracer.model.CustomException.class)
    public void mapRowInvalidAdditionalDetailsJsonTest() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        stubCoreColumns(rs);
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue("not-json");
        when(rs.getObject("additional_details")).thenReturn(pgObject);
        rowMapper.mapRow(rs, 0);
    }

    private void stubCoreColumns(ResultSet rs) throws Exception {
        when(rs.getString("created_by")).thenReturn("system");
        when(rs.getLong("created_time")).thenReturn(1L);
        when(rs.getString("last_modified_by")).thenReturn("system");
        when(rs.getLong("last_modified_time")).thenReturn(2L);
        when(rs.getString("user_uuid")).thenReturn("user-1");
        when(rs.getString("user_name")).thenReturn("user");
        when(rs.getString("mobile_number")).thenReturn("9999999999");
        when(rs.getString("email_id")).thenReturn("a@b.com");
        when(rs.getString("name")).thenReturn("Test User");
        when(rs.getString("user_tenant_id")).thenReturn("pb");
        when(rs.getString("txn_id")).thenReturn("TXN1");
        when(rs.getString("txn_amount")).thenReturn("100");
        when(rs.getString("txn_status")).thenReturn("PENDING");
        when(rs.getString("txn_status_msg")).thenReturn(null);
        when(rs.getString("gateway")).thenReturn("AXIS");
        when(rs.getString("bill_id")).thenReturn("BILL1");
        when(rs.getString("product_info")).thenReturn("PT");
        when(rs.getString("tenant_id")).thenReturn("pb");
        when(rs.getString("gateway_txn_id")).thenReturn("GW1");
        when(rs.getString("gateway_payment_mode")).thenReturn("CARD");
        when(rs.getString("gateway_status_code")).thenReturn("200");
        when(rs.getString("gateway_status_msg")).thenReturn("OK");
        when(rs.getString("receipt")).thenReturn(null);
        when(rs.getString("consumer_code")).thenReturn("PT-1");
    }
}