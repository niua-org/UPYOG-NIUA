package org.egov.pg.web.controllers;

import org.egov.common.contract.request.RequestInfo;
import org.egov.pg.models.PaymentRefund;
import org.egov.pg.models.PaymentRequest;
import org.egov.pg.models.Refund;
import org.egov.pg.service.RefundService;
import org.egov.pg.web.models.RefundCriteria;
import org.egov.pg.web.models.RequestInfoWrapper;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Collections;
import java.util.HashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class RefundControllerTest {

    @Mock
    private RefundService refundService;

    private RefundController controller;

    @Before
    public void setUp() {
        controller = new RefundController(refundService);
    }

    @Test
    public void refundV1InitiateTest() {
        PaymentRefund paymentRefund = PaymentRefund.builder().refundId("RF-1").build();
        when(refundService.processRefund(any(PaymentRequest.class))).thenReturn(paymentRefund);

        PaymentRequest request = PaymentRequest.builder()
                .requestInfo(new RequestInfo())
                .build();
        ResponseEntity<?> response = controller.refundV1Initiate(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
    }

    @Test
    public void refundV1SearchPostTest() {
        when(refundService.getRefundTransaction(any(RefundCriteria.class)))
                .thenReturn(Collections.singletonList(Refund.builder().refundId("RF-2").build()));

        RequestInfoWrapper wrapper = new RequestInfoWrapper(new RequestInfo());
        RefundCriteria criteria = RefundCriteria.builder().tenantId("pb").build();
        ResponseEntity<?> response = controller.refundV1SearchPost(wrapper, criteria);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(refundService).getRefundTransaction(any(RefundCriteria.class));
    }

    @Test
    public void refundV1UpdatePostTest() {
        when(refundService.updateRefundTransaction(any(), any()))
                .thenReturn(Collections.emptyList());

        RequestInfoWrapper wrapper = new RequestInfoWrapper(new RequestInfo());
        ResponseEntity<?> response = controller.refundV1UpdatePost(wrapper, new HashMap<>());
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }
}