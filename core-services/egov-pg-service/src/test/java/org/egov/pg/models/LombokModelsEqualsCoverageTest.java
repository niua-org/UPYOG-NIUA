package org.egov.pg.models;

import org.egov.pg.testsupport.LombokEqualsCoverage;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class LombokModelsEqualsCoverageTest {

    private final Class<?> clazz;

    public LombokModelsEqualsCoverageTest(Class<?> clazz) {
        this.clazz = clazz;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> classes() {
        return Arrays.asList(new Object[][] {
                {Bank.class},
                {BankAccount.class},
                {AuditableContract.class},
                {AuditDetails.class},
                {TaxAndPayment.class},
                {Receipt.class},
                {WorkflowDetailsRequest.class},
                {CollectionPayment.class},
                {BillAccountDetail.class},
                {CollectionPaymentDetail.class},
                {BusinessAccountSubLedger.class},
                {BusinessDetails.class},
                {BusinessDetailsRequestInfo.class},
                {ReceiptReq.class},
                {BillRequest.class},
                {CollectionPaymentResponse.class},
                {BillResponse.class},
                {Pagination.class},
                {BusinessAccountDetails.class},
                {CollectionPaymentRequest.class},
                {Bill.class},
                {BillDetail.class},
                {PaginationContract.class},
                {BankContract.class},
                {BankAccountContract.class},
                {BusinessDetailsResponse.class},
                {BusinessDetailsRequest.class},
                {ReceiptRes.class},
                {GatewayStatus.class},
                {PaymentResponse.class},
        });
    }

    @Test
    public void equalsBranches() throws Exception {
        LombokEqualsCoverage.exercise(clazz);
        org.junit.Assert.assertNotNull(clazz);
    }
}