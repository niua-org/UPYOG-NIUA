package org.egov.pg.web.models;

import org.egov.pg.testsupport.BeanExercise;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class WebModelsBeanCoverageTest {

    private final Class<?> modelClass;

    public WebModelsBeanCoverageTest(Class<?> modelClass) {
        this.modelClass = modelClass;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][] {
                {Payment.class},
                {PaymentSearchResponse.class},
                {TransactionSearchResponse.class},
                {RequestInfo.class},
                {UserResponse.class},
                {Error.class},
                {ErrorRes.class},
                {Role.class},
                {TenantRole.class},
                {UserInfo.class},
                {SMSRequest.class},
                {TransactionResponse.class},
                {TransactionCreateResponse.class},
        });
    }

    @Test
    public void exerciseGettersSettersAndEquals() throws Exception {
        org.junit.Assert.assertNotNull(modelClass);
        BeanExercise.exercise(modelClass);
    }
}