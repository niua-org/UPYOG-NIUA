package org.egov.pg.web.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class WebLombokModelsEqualsCoverageTest {

    private final Class<?> clazz;

    public WebLombokModelsEqualsCoverageTest(Class<?> clazz) {
        this.clazz = clazz;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> classes() {
        return Arrays.asList(new Object[][] {
                {UserResponse.class},
                {Payment.class},
                {PaymentSearchResponse.class},
                {TransactionSearchResponse.class},
                {RequestInfo.class},
                {Error.class},
                {ErrorRes.class},
                {TransactionRequest.class},
                {TransactionCriteria.class},
        });
    }

    @Test
    public void equalsBranches() throws Exception {
        org.junit.Assert.assertNotNull(clazz);
        LombokEqualsCoverage.exercise(clazz);
    }
}