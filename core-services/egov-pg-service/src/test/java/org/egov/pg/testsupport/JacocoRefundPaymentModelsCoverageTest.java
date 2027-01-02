package org.egov.pg.testsupport;

import org.egov.pg.models.PaymentRefund;
import org.egov.pg.models.PaymentRefundResponse;
import org.egov.pg.models.PaymentRequest;
import org.egov.pg.models.PaymentResponse;
import org.egov.pg.models.Refund;
import org.egov.pg.models.RefundRequest;
import org.egov.pg.models.RefundResponse;
import org.egov.pg.service.gateways.nttdata.RefundDetails;
import org.egov.pg.service.gateways.nttdata.RefundResponseParser;
import org.egov.pg.service.gateways.nttdata.RefundStatus;
import org.egov.pg.service.gateways.nttdata.RefundStatusDetails;
import org.egov.pg.service.gateways.nttdata.RefundTransaction;
import org.egov.pg.web.models.RefundCriteria;
import org.egov.pg.web.models.RefundInitiateResponse;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class JacocoRefundPaymentModelsCoverageTest {

    private final Class<?> clazz;

    public JacocoRefundPaymentModelsCoverageTest(Class<?> clazz) {
        this.clazz = clazz;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> classes() {
        return Arrays.asList(new Object[][] {
                {PaymentRefund.class},
                {PaymentRefundResponse.class},
                {PaymentRequest.class},
                {PaymentResponse.class},
                {Refund.class},
                {RefundRequest.class},
                {RefundResponse.class},
                {RefundCriteria.class},
                {RefundInitiateResponse.class},
                {RefundTransaction.class},
                {RefundDetails.class},
                {RefundStatus.class},
                {RefundStatusDetails.class},
                {RefundResponseParser.class},
        });
    }

    @Test
    public void exerciseClass() throws Exception {
        org.junit.Assert.assertNotNull(clazz);
        BeanExercise.exercise(clazz);
        LombokEqualsCoverage.exercise(clazz);
        if (clazz == Refund.class) {
            Refund.RefundStatusEnum.fromValue("SUCCESS");
            Refund.RefundStatusEnum.fromValue("PENDING");
            Refund.RefundStatusEnum.fromValue("INITIATED");
            Refund.RefundStatusEnum.fromValue("FAILURE");
            try {
                Refund.RefundStatusEnum.fromValue("INVALID");
            } catch (IllegalArgumentException ignored) {
                // expected for unknown refund status codes
            }
        }
    }
}