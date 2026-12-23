package org.egov.pg.smoke;

import org.egov.pg.service.GatewayService;
import org.egov.pg.service.TransactionService;
import org.egov.pg.web.controllers.RedirectController;
import org.egov.pg.web.controllers.TransactionsApiController;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Module-level smoke tests: critical HTTP endpoints with mocked services (no external infra).
 */
@RunWith(MockitoJUnitRunner.class)
public class EgovPgApiSmokeTest {

    private MockMvc transactionsMvc;
    private MockMvc redirectMvc;

    @Mock
    private TransactionService transactionService;

    @Mock
    private GatewayService gatewayService;

    @Before
    public void setUp() {
        transactionsMvc = MockMvcBuilders.standaloneSetup(
                new TransactionsApiController(transactionService, gatewayService)).build();
        RedirectController redirectController = new RedirectController(transactionService);
        ReflectionTestUtils.setField(redirectController, "defaultURL", "https://example.org/citizen");
        ReflectionTestUtils.setField(redirectController, "returnUrlKey", "originalreturnurl");
        redirectMvc = MockMvcBuilders.standaloneSetup(redirectController).build();
    }

    @Test
    public void gatewaySearch_returnsOk() throws Exception {
        when(gatewayService.getActiveGateways()).thenReturn(Collections.singleton("PAYTM"));
        transactionsMvc.perform(post("/gateway/v1/_search"))
                .andExpect(status().isOk());
    }

    @Test
    public void transactionCreate_missingBody_returnsBadRequest() throws Exception {
        transactionsMvc.perform(post("/transaction/v1/_create")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().is4xxClientError());
    }

    @Test
    public void redirect_acceptsFormPost() throws Exception {
        when(transactionService.getTransactions(any())).thenReturn(Collections.emptyList());
        redirectMvc.perform(post("/transaction/v1/_redirect")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .content("eg_pg_txnid=SMOKE1"))
                .andExpect(status().is3xxRedirection());
    }
}