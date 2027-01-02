package org.egov.pg.web.controllers;

import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.TransactionService;
import org.egov.pg.web.models.TransactionCriteria;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.lang.reflect.Method;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RedirectControllerReflectionTest {

    @Mock
    private TransactionService transactionService;

    private RedirectController controller;

    @Before
    public void setUp() {
        controller = new RedirectController(transactionService);
        ReflectionTestUtils.setField(controller, "defaultURL", "https://example.org/citizen");
        ReflectionTestUtils.setField(controller, "returnUrlKey", "originalreturnurl");
    }

    @Test
    public void methodLoadsReturnUrlFromFormWhenParamMissingTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("originalreturnurl", "https://example.org/from-form-key");
        form.add(PgConstants.PG_TXN_IN_LABEL, "TXN1");

        ResponseEntity<Object> response = invokeMethod(form, null, "TXN1", null);
        assertEquals(HttpStatus.FOUND, response.getStatusCode());
        HttpHeaders headers = (HttpHeaders) response.getHeaders();
        assertNotNull(headers.getLocation());
    }

    @Test
    public void resolveTxnIdFromFormLabelTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(PgConstants.PG_TXN_IN_LABEL, "LABEL_TXN");
        String txnId = invokeResolveTxnId(form, null, null, null);
        assertEquals("LABEL_TXN", txnId);
    }

    @Test
    public void resolveTxnIdFromFormLabelNonNullSkipsReturnUrlSplitTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(PgConstants.PG_TXN_IN_LABEL, "DIRECT_TXN");
        String returnUrl = "https://example.org/r?" + PgConstants.PG_TXN_IN_LABEL + "=OTHER";
        String txnId = invokeResolveTxnId(form, null, null, returnUrl);
        assertEquals("DIRECT_TXN", txnId);
    }

    @Test
    public void resolveTxnIdFromFormLabelNullUsesReturnUrlSplitTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.put(PgConstants.PG_TXN_IN_LABEL, Collections.singletonList((String) null));
        String returnUrl = "https://example.org/r?" + PgConstants.PG_TXN_IN_LABEL + "=SPLIT_TXN&tail=1";
        String txnId = invokeResolveTxnId(form, null, null, returnUrl);
        assertEquals("SPLIT_TXN&tail=1", txnId);
    }

    @Test
    public void resolveTxnIdFromReturnUrlQueryWithoutFormLabelTest() throws Exception {
        String returnUrl = "https://example.org/r?" + PgConstants.PG_TXN_IN_LABEL + "=URL_TXN";
        String txnId = invokeResolveTxnId(new LinkedMultiValueMap<>(), null, null, returnUrl);
        assertEquals("URL_TXN", txnId);
    }

    @Test
    public void resolveTxnIdFromNttFormLabelTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(PgConstants.PG_TXN_IN_LABEL_NTTDATA, "NTT_TXN");
        String txnId = invokeResolveTxnId(form, null, null, null);
        assertEquals("NTT_TXN", txnId);
    }

    @Test
    public void resolveTxnIdPrefersParamOverFormLabelTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(PgConstants.PG_TXN_IN_LABEL, "FROM_FORM");
        String txnId = invokeResolveTxnId(form, "PARAM_TXN", null, null);
        assertEquals("PARAM_TXN", txnId);
    }

    @Test
    public void buildRedirectHeadersNttGatewayBranchTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("originalreturnurl", "https://example.org/ntt-return");
        form.add("encData", "enc");
        form.add("merchId", "m1");
        form.add(PgConstants.PG_TXN_IN_LABEL_NTTDATA, "NTT_TXN");
        HttpHeaders headers = invokeBuildRedirectHeaders(form, "https://example.org/ntt-return", "NTT_TXN", "NTTDATA");
        assertNotNull(headers.getLocation());
    }

    @Test
    public void buildRedirectHeadersNttGatewayUsesDefaultUrlWhenReturnMissingTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("encData", "enc");
        HttpHeaders headers = invokeBuildRedirectHeaders(form, null, "NTT_TXN", "NTTDATA");
        assertNotNull(headers.getLocation());
        assertTrue(headers.getLocation().toString().contains("citizen"));
    }

    @Test
    public void resolveTxnIdFromNttLabelWhenPgLabelAbsentTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(PgConstants.PG_TXN_IN_LABEL_NTTDATA, "ONLY_NTT");
        assertEquals("ONLY_NTT", invokeResolveTxnId(form, null, null, null));
    }

    @Test
    public void resolveTxnIdKeepsNullWhenFormLabelEmptyAndReturnUrlUnrelatedTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.put(PgConstants.PG_TXN_IN_LABEL, java.util.Collections.singletonList(""));
        String txnId = invokeResolveTxnId(form, null, null, "https://example.org/plain");
        assertEquals("", txnId);
    }

    @Test
    public void resolveTxnIdUsesNttAlternateRequestParamTest() throws Exception {
        assertEquals("NTT_PARAM", invokeResolveTxnId(new LinkedMultiValueMap<>(), null, "NTT_PARAM", null));
    }

    @Test
    public void buildRedirectHeadersNttGatewayLowerCaseTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        HttpHeaders headers = invokeBuildRedirectHeaders(form, null, "NTT_TXN", "nttdata");
        assertNotNull(headers.getLocation());
    }

    @Test
    public void resolveTxnIdSkipsNttLabelWhenTxnIdAlreadySetTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(PgConstants.PG_TXN_IN_LABEL_NTTDATA, "IGNORED");
        assertEquals("EXISTING", invokeResolveTxnId(form, "EXISTING", null, null));
    }

    @Test
    public void resolveTxnIdNullLabelValueWithoutReturnUrlQueryTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.put(PgConstants.PG_TXN_IN_LABEL, java.util.Collections.singletonList(null));
        assertNull(invokeResolveTxnId(form, null, null, "https://example.org/no-query-here"));
    }

    @Test
    public void resolveTxnIdNullLabelAndNullReturnUrlTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.put(PgConstants.PG_TXN_IN_LABEL, java.util.Collections.singletonList(null));
        assertNull(invokeResolveTxnId(form, null, null, null));
    }

    @Test
    public void resolveTxnIdReturnUrlSplitWhenFormLabelNullTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.put(PgConstants.PG_TXN_IN_LABEL, java.util.Collections.singletonList(null));
        String returnUrl = "https://example.org/x?" + PgConstants.PG_TXN_IN_LABEL + "=SPLIT_ME";
        assertEquals("SPLIT_ME", invokeResolveTxnId(form, null, null, returnUrl));
    }

    @Test
    public void resolveTxnIdSkipsReturnUrlBranchWhenTxnIdPresentTest() throws Exception {
        String returnUrl = "https://example.org/r?" + PgConstants.PG_TXN_IN_LABEL + "=IGNORED";
        assertEquals("ALREADY", invokeResolveTxnId(new LinkedMultiValueMap<>(), "ALREADY", null, returnUrl));
    }

    @Test
    public void resolveTxnIdReturnUrlBranchWithoutLabelParamTest() throws Exception {
        assertNull(invokeResolveTxnId(new LinkedMultiValueMap<>(), null, null, "https://example.org/no-label"));
    }

    @Test
    public void buildRedirectHeadersNonNttGatewayUsesFallbackTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("originalreturnurl", "https://example.org/fallback");
        HttpHeaders headers = invokeBuildRedirectHeaders(form, "https://example.org/fallback", "TXN", "PAYTM");
        assertNotNull(headers.getLocation());
    }

    @Test
    public void buildRedirectHeadersPaygovBranchTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("originalreturnurl", "https://example.org/paygov");
        HttpHeaders headers = invokeBuildRedirectHeaders(form, "https://example.org/paygov", "TXN", "PAYGOV");
        assertNotNull(headers.getLocation());
        String location = headers.getLocation().toString();
        assertTrue(location.startsWith("https://example.org/paygov"));
        assertTrue(location.contains("eg_pg_txnid=TXN"));
        assertEquals(1, location.split("eg_pg_txnid=").length - 1);
    }

    @Test
    public void resolveTxnIdFromIciciMerchantTxnNoTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("merchantTxnNo", "ICICI_TXN_1");
        assertEquals("ICICI_TXN_1", invokeResolveTxnId(form, null, null, null));
    }

    @Test
    public void buildRedirectHeadersIciciAppendsTxnIdAndStripsGatewayFieldsTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secureHash", "hash");
        form.add("merchantId", "mid");
        form.add("merchantTxnNo", "ICICI_TXN");
        HttpHeaders headers = invokeBuildRedirectHeaders(form, "https://example.org/icici/callback", "ICICI_TXN",
                "ICICI");
        assertNotNull(headers.getLocation());
        String location = headers.getLocation().toString();
        assertTrue(location.contains("eg_pg_txnid=ICICI_TXN"));
        assertTrue(!location.contains("secureHash"));
        assertTrue(!location.contains("merchantTxnNo"));
    }

    @Test
    public void buildRedirectHeadersIciciUsesDefaultWhenReturnUrlMissingTest() throws Exception {
        HttpHeaders headers = invokeBuildRedirectHeaders(new LinkedMultiValueMap<>(), null, "ICICI_TXN", "ICICI");
        assertNotNull(headers.getLocation());
        assertTrue(headers.getLocation().toString().contains("citizen"));
    }

    @Test
    public void buildRedirectHeadersIciciSkipsTxnAppendWhenAlreadyPresentTest() throws Exception {
        String returnUrl = "https://example.org/icici?eg_pg_txnid=ALREADY";
        HttpHeaders headers = invokeBuildRedirectHeaders(new LinkedMultiValueMap<>(), returnUrl, "ICICI_TXN", "icici");
        assertEquals(returnUrl, headers.getLocation().toString());
    }

    @Test
    public void buildRedirectHeadersIciciKeepsReturnUrlWhenTxnIdMissingTest() throws Exception {
        String returnUrl = "https://example.org/icici/callback";
        HttpHeaders headers = invokeBuildRedirectHeaders(new LinkedMultiValueMap<>(), returnUrl, null, "ICICI");
        assertEquals(returnUrl, headers.getLocation().toString());
    }

    @Test
    public void buildRedirectHeadersIciciUsesQuestionMarkWhenReturnUrlHasNoQueryTest() throws Exception {
        String returnUrl = "https://example.org/icici/callback";
        HttpHeaders headers = invokeBuildRedirectHeaders(new LinkedMultiValueMap<>(), returnUrl, "TXN_Q", "ICICI");
        assertEquals("https://example.org/icici/callback?eg_pg_txnid=TXN_Q", headers.getLocation().toString());
    }

    @Test
    public void buildRedirectHeadersIciciUsesAmpersandWhenReturnUrlHasQueryTest() throws Exception {
        String returnUrl = "https://example.org/icici/callback?foo=1";
        HttpHeaders headers = invokeBuildRedirectHeaders(new LinkedMultiValueMap<>(), returnUrl, "TXN_A", "ICICI");
        assertEquals("https://example.org/icici/callback?foo=1&eg_pg_txnid=TXN_A", headers.getLocation().toString());
    }

    @Test
    public void buildRedirectHeadersPaygovOmitsTxnIdWhenTxnIdNullTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        HttpHeaders headers = invokeBuildRedirectHeaders(form, "https://example.org/paygov", null, "PAYGOV");
        assertNotNull(headers.getLocation());
        assertTrue(!headers.getLocation().toString().contains("eg_pg_txnid"));
    }

    @Test
    public void buildRedirectHeadersUsesFormReturnUrlInElseBranchTest() throws Exception {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("originalreturnurl", "https://example.org/fallback-form");
        HttpHeaders headers = invokeBuildRedirectHeaders(form, null, "TXN", null);
        assertNotNull(headers.getLocation());
        assertNull(invokeResolveGateway(null));
    }

    @Test
    public void resolveGatewayReturnsGatewayWhenTxnFoundTest() throws Exception {
        when(transactionService.getTransactions(any(TransactionCriteria.class)))
                .thenReturn(Collections.singletonList(Transaction.builder().gateway("PAYGOV").build()));
        assertEquals("PAYGOV", invokeResolveGateway("TXN"));
    }

    private ResponseEntity<Object> invokeMethod(MultiValueMap<String, String> form, String returnUrlParam,
                                                String txnParam, String nttParam) throws Exception {
        Method method = RedirectController.class.getDeclaredMethod("method", MultiValueMap.class, String.class,
                String.class, String.class);
        method.setAccessible(true);
        @SuppressWarnings("unchecked")
        ResponseEntity<Object> response = (ResponseEntity<Object>) method.invoke(controller, form, returnUrlParam,
                txnParam, nttParam);
        return response;
    }

    private String invokeResolveTxnId(MultiValueMap<String, String> form, String txnParam, String nttParam,
                                      String returnUrl) throws Exception {
        Method method = RedirectController.class.getDeclaredMethod("resolveTxnId", MultiValueMap.class, String.class,
                String.class, String.class);
        method.setAccessible(true);
        return (String) method.invoke(controller, form, txnParam, nttParam, returnUrl);
    }

    private HttpHeaders invokeBuildRedirectHeaders(MultiValueMap<String, String> form, String returnUrl, String txnId,
                                                   String gateway) throws Exception {
        Method method = RedirectController.class.getDeclaredMethod("buildRedirectHeaders", MultiValueMap.class,
                String.class, String.class, String.class);
        method.setAccessible(true);
        return (HttpHeaders) method.invoke(controller, form, returnUrl, txnId, gateway);
    }

    private String invokeResolveGateway(String txnId) throws Exception {
        Method method = RedirectController.class.getDeclaredMethod("resolveGateway", String.class);
        method.setAccessible(true);
        return (String) method.invoke(controller, txnId);
    }
}