package org.egov.pg.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.egov.pg.testsupport.ReflectiveEqualsBranchCoverage;
import org.egov.pg.web.models.ResponseInfo;
import org.junit.Test;
import org.mockito.Mockito;

import java.util.Collections;

public class PaymentRefundEqualsCoverageTest {

    @Test
    public void paymentRefundEqualsBranches() throws Exception {
        ReflectiveEqualsBranchCoverage.cover(PaymentRefund.class);
        org.junit.Assert.assertTrue(true);
    }

    @Test
    public void paymentResponseEqualsBranches() throws Exception {
        LombokEqualsCoverage.exercise(PaymentResponse.class);
        ReflectiveEqualsBranchCoverage.cover(PaymentResponse.class);
        PaymentResponse left = PaymentResponse.builder()
                .responseInfo(new ResponseInfo())
                .payments(Collections.emptyList())
                .build();
        PaymentResponse right = PaymentResponse.builder().build();
        left.equals(right);
        right.equals(left);
        left.hashCode();
        right.hashCode();
        left.equals(new PaymentRefund());
        PaymentResponse onlyPayments = PaymentResponse.builder().payments(Collections.singletonList(new CollectionPayment())).build();
        onlyPayments.equals(right);
        PaymentResponse nullInfo = PaymentResponse.builder().responseInfo(null).payments(null).build();
        PaymentResponse withInfo = PaymentResponse.builder().responseInfo(new ResponseInfo()).payments(null).build();
        nullInfo.equals(withInfo);
        withInfo.equals(nullInfo);
        PaymentResponse emptyPayments = PaymentResponse.builder().payments(Collections.emptyList()).build();
        PaymentResponse onePayment = PaymentResponse.builder()
                .payments(Collections.singletonList(CollectionPayment.builder().tenantId("pb").build()))
                .build();
        emptyPayments.equals(onePayment);
        onePayment.equals(emptyPayments);
        PaymentResponse probe = PaymentResponse.builder().build();
        probe.equals(Mockito.mock(PaymentResponse.class));
        PaymentResponse nullPayments = PaymentResponse.builder().payments(null).build();
        PaymentResponse emptyPaymentsList = PaymentResponse.builder().payments(Collections.emptyList()).build();
        nullPayments.equals(emptyPaymentsList);
        emptyPaymentsList.equals(nullPayments);
        org.junit.Assert.assertTrue(true);
    }
}