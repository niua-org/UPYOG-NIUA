package org.egov.pg.service.gateways.nttdata;

import org.egov.pg.testsupport.BeanExercise;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class NttdataBeanCoverageTest {

    private final Class<?> clazz;

    public NttdataBeanCoverageTest(Class<?> clazz) {
        this.clazz = clazz;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][] {
                {BankDetails.class},
                {BillingInfo.class},
                {CustDetails.class},
                {Extras.class},
                {HeadDetails.class},
                {MerchDetails.class},
                {PayDetails.class},
                {PayInstrument.class},
                {PayModeSpecificData.class},
                {ProdDetails.class},
                {ResponseDetails.class},
                {ResponseParser.class},
                {ResponseUrls.class},
                {ServerResponse.class},
                {SettlementDetails.class},
                {OtsTransaction.class},
        });
    }

    @Test
    public void exerciseGettersAndSetters() throws Exception {
        BeanExercise.exercise(clazz);
        org.junit.Assert.assertNotNull(clazz);
    }
}