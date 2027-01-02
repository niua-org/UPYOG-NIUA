package org.egov.pg.service.gateways;

import org.egov.pg.service.gateways.paygov.PayGovGatewayStatusResponse;
import org.egov.pg.service.gateways.paytm.PaytmResponse;
import org.egov.pg.service.gateways.payu.PayuResponse;
import org.egov.pg.service.gateways.phonepe.PhonepeResponse;
import org.egov.pg.testsupport.BeanExercise;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class GatewaysBeanCoverageTest {

    private final Class<?> clazz;

    public GatewaysBeanCoverageTest(Class<?> clazz) {
        this.clazz = clazz;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][] {
                {PayuResponse.class},
                {PaytmResponse.class},
                {PhonepeResponse.class},
                {PayGovGatewayStatusResponse.class},
        });
    }

    @Test
    public void exerciseGettersSettersAndEquals() throws Exception {
        BeanExercise.exercise(clazz);
        org.junit.Assert.assertNotNull(clazz);
    }
}