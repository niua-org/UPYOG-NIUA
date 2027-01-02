package org.egov.pg.testsupport;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

import org.egov.pg.models.AccountCodePurposeContract;
import org.egov.pg.models.AccountDetailTypeContract;
import org.egov.pg.models.AuditableContract;
import org.egov.pg.models.AuditDetails;
import org.egov.pg.models.Bank;
import org.egov.pg.models.BankAccountResponse;
import org.egov.pg.models.BankBranchContract;
import org.egov.pg.models.Bill;
import org.egov.pg.models.BillAccountDetail;
import org.egov.pg.models.BillDetail;
import org.egov.pg.models.BillRequest;
import org.egov.pg.models.BillResponse;
import org.egov.pg.models.BusinessAccountDetails;
import org.egov.pg.models.BusinessAccountSubLedger;
import org.egov.pg.models.BusinessDetails;
import org.egov.pg.models.BusinessDetailsRequestInfo;
import org.egov.pg.models.ChartOfAccountDetailContract;
import org.egov.pg.models.CollectionPayment;
import org.egov.pg.models.CollectionPaymentDetail;
import org.egov.pg.models.CollectionPaymentRequest;
import org.egov.pg.models.CollectionPaymentResponse;
import org.egov.pg.models.FundContract;
import org.egov.pg.models.Pagination;
import org.egov.pg.models.PaginationContract;
import org.egov.pg.models.Receipt;
import org.egov.pg.models.ReceiptReq;
import org.egov.pg.models.ReceiptRes;
import org.egov.pg.models.TaxAndPayment;
import org.egov.pg.models.WorkflowDetailsRequest;
import org.egov.pg.web.models.UserResponse;

@RunWith(Parameterized.class)
public class JacocoRemainingModelsCoverageTest {

    private final Class<?> clazz;

    public JacocoRemainingModelsCoverageTest(Class<?> clazz) {
        this.clazz = clazz;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> classes() {
        return Arrays.asList(new Object[][] {
                {AccountCodePurposeContract.class},
                {AccountDetailTypeContract.class},
                {AuditableContract.class},
                {AuditDetails.class},
                {Bank.class},
                {BankAccountResponse.class},
                {BankBranchContract.class},
                {Bill.class},
                {BillAccountDetail.class},
                {BillDetail.class},
                {BillRequest.class},
                {BillResponse.class},
                {BusinessAccountDetails.class},
                {BusinessAccountSubLedger.class},
                {BusinessDetails.class},
                {BusinessDetailsRequestInfo.class},
                {ChartOfAccountDetailContract.class},
                {CollectionPayment.class},
                {CollectionPaymentDetail.class},
                {CollectionPaymentRequest.class},
                {CollectionPaymentResponse.class},
                {FundContract.class},
                {Pagination.class},
                {PaginationContract.class},
                {Receipt.class},
                {ReceiptReq.class},
                {ReceiptRes.class},
                {TaxAndPayment.class},
                {WorkflowDetailsRequest.class},
                {UserResponse.class}
        });
    }

    @Test
    public void lombokEqualsBranches() throws Exception {
        org.junit.Assert.assertNotNull(clazz);
        LombokEqualsCoverage.exercise(clazz);
        BeanExercise.exercise(clazz);
    }

    @Test
    public void equalsRejectsNullArgument() throws Exception {
        Object instance = org.egov.pg.testsupport.BeanExercise.newInstanceForTest(clazz);
        if (instance == null) {
            return;
        }
        java.lang.reflect.Method equals = clazz.getMethod("equals", Object.class);
        org.junit.Assert.assertFalse((Boolean) equals.invoke(instance, new Object[] { null }));
    }
}
