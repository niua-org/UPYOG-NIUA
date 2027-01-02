package org.egov.pg.service;

import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.tracer.model.CustomException;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.egov.pg.models.Refund;

import java.util.Optional;
import java.util.Set;

import static junit.framework.TestCase.assertEquals;
import static junit.framework.TestCase.assertFalse;
import static junit.framework.TestCase.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class GatewayServiceTest {

    @Mock
    private Gateway activeGateway;
    @Mock
    private Gateway inactiveGateway;

    private GatewayService gatewayService;

    @Before
    public void setUp() {
        when(activeGateway.gatewayName()).thenReturn("paytm");
        when(activeGateway.isActive()).thenReturn(true);
        when(activeGateway.transactionIdKeyInResponse()).thenReturn("ORDERID");
        when(activeGateway.generateRedirectURI(any(Transaction.class))).thenReturn(URI.create("https://gateway/pay"));
        when(activeGateway.fetchStatus(any(Transaction.class), anyMap())).thenAnswer(inv -> inv.getArgument(0));

        when(inactiveGateway.gatewayName()).thenReturn("disabled");
        when(inactiveGateway.isActive()).thenReturn(false);
        when(inactiveGateway.transactionIdKeyInResponse()).thenReturn("disabledTxn");

        gatewayService = new GatewayService(java.util.Arrays.asList(activeGateway, inactiveGateway));
    }

    @Test
    public void getTxnIdIsCaseInsensitiveTest() {
        Map<String, String> params = new HashMap<>();
        params.put("orderid", "TXN-123");
        Optional<String> txnId = gatewayService.getTxnId(params);
        assertTrue(txnId.isPresent());
        assertEquals("TXN-123", txnId.get());
    }

    @Test
    public void getTxnIdFromPgLabelTest() {
        Map<String, String> params = new HashMap<>();
        params.put(PgConstants.PG_TXN_IN_LABEL, "EG_TXN");
        Optional<String> txnId = gatewayService.getTxnId(params);
        assertEquals("EG_TXN", txnId.get());
    }

    @Test
    public void getTxnIdEmptyWhenMissingTest() {
        assertFalse(gatewayService.getTxnId(Collections.singletonMap("other", "x")).isPresent());
    }

    @Test
    public void getTxnIdMatchesKeysCaseInsensitivelyTest() {
        assertTrue(gatewayService.getTxnId(Collections.singletonMap("OrDeRiD", "TXN-123")).isPresent());
    }

    @Test
    public void getActiveGatewaysListsRegisteredGatewaysTest() {
        Set<String> gateways = gatewayService.getActiveGateways();
        assertTrue(gateways.contains("PAYTM"));
        assertTrue(gateways.contains("DISABLED"));
    }

    @Test
    public void initiateTxnActiveGatewayTest() {
        Transaction transaction = Transaction.builder().gateway("PAYTM").build();
        URI uri = gatewayService.initiateTxn(transaction);
        assertEquals("https://gateway/pay", uri.toString());
    }

    @Test(expected = CustomException.class)
    public void initiateTxnInactiveGatewayTest() {
        gatewayService.initiateTxn(Transaction.builder().gateway("DISABLED").build());
    }

    @Test(expected = CustomException.class)
    public void initiateTxnUnknownGatewayTest() {
        gatewayService.initiateTxn(Transaction.builder().gateway("UNKNOWN").build());
    }

    @Test
    public void getLiveStatusDelegatesToGatewayTest() {
        Transaction current = Transaction.builder().gateway("PAYTM").txnId("T1").build();
        Transaction result = gatewayService.getLiveStatus(current, Collections.emptyMap());
        assertEquals("T1", result.getTxnId());
    }

    @Test
    public void isGatewayActiveTest() {
        assertTrue(gatewayService.isGatewayActive("PAYTM"));
        assertFalse(gatewayService.isGatewayActive("DISABLED"));
        assertFalse(gatewayService.isGatewayActive("MISSING"));
        assertFalse(gatewayService.isGatewayActive(null));
    }

    @Test(expected = IllegalStateException.class)
    public void constructorFailsWhenGatewaysNullTest() {
        new GatewayService(null);
    }

    @Test
    public void emptyGatewayRegistrationTest() {
        GatewayService emptyGateways = new GatewayService(Collections.emptyList());
        assertTrue(emptyGateways.getActiveGateways().isEmpty());
        assertFalse(emptyGateways.isGatewayActive("PAYTM"));
    }

    @Test
    public void initializeSkipsPopulationWhenGatewayMapAlreadyFilledTest() throws Exception {
        GatewayService service = new GatewayService(Collections.singletonList(activeGateway));
        java.util.Map<String, org.egov.pg.models.GatewayStatus> prebuilt = new java.util.HashMap<>();
        prebuilt.put("EXISTING", new org.egov.pg.models.GatewayStatus(activeGateway, true));
        ReflectionTestUtils.setField(service, "gatewayMap", prebuilt);
        ReflectionTestUtils.setField(service, "txnIdsKeySet", new java.util.LinkedHashSet<String>());
        Method init = GatewayService.class.getDeclaredMethod("initialize");
        init.setAccessible(true);
        init.invoke(service);
        assertTrue(service.isGatewayActive("EXISTING"));
    }

    @Test
    public void initiateRefundDelegatesToGatewayTest() {
        Refund refund = Refund.builder().gateway("PAYTM").refundId("RF-1").build();
        Refund gatewayRefund = Refund.builder().refundId("RF-1").build();
        when(activeGateway.initiateRefund(any())).thenReturn(gatewayRefund);
        assertEquals("RF-1", gatewayService.initiateRefund(refund).getRefundId());
    }

    @Test(expected = CustomException.class)
    public void initiateRefundInactiveGatewayTest() {
        gatewayService.initiateRefund(Refund.builder().gateway("DISABLED").build());
    }

    @Test
    public void getRefundLiveStatusDelegatesTest() {
        Refund current = Refund.builder().gateway("PAYTM").build();
        when(activeGateway.fetchRefundStatus(current)).thenReturn(current);
        assertEquals(current, gatewayService.getRefundLiveStatus(current));
    }

    @Test(expected = IllegalStateException.class)
    public void initializeFailsWhenGatewayListNullTest() throws Exception {
        GatewayService service = new GatewayService(Collections.emptyList());
        ReflectionTestUtils.setField(service, "txnIdsKeySet", new java.util.LinkedHashSet<String>());
        ReflectionTestUtils.setField(service, "gatewayMap", new java.util.HashMap<String, org.egov.pg.models.GatewayStatus>());
        ReflectionTestUtils.setField(service, "gateways", null);
        Method init = GatewayService.class.getDeclaredMethod("initialize");
        init.setAccessible(true);
        try {
            init.invoke(service);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw (Exception) e.getCause();
        }
    }
}