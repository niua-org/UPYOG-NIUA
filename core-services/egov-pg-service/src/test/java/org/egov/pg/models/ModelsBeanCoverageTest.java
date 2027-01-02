package org.egov.pg.models;

import org.egov.pg.testsupport.BeanExercise;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

import java.util.Arrays;
import java.util.Collection;

@RunWith(Parameterized.class)
public class ModelsBeanCoverageTest {

    private final Class<?> modelClass;

    public ModelsBeanCoverageTest(Class<?> modelClass) {
        this.modelClass = modelClass;
    }

    @Parameters(name = "{0}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][] {
                {AccountCodePurpose.class},
                {AccountCodePurposeContract.class},
                {AccountDetailTypeContract.class},
                {AuditDetails.class},
                {AuditableContract.class},
                {Bank.class},
                {BankAccount.class},
                {BankAccountContract.class},
                {BankAccountResponse.class},
                {BankBranch.class},
                {BankBranchContract.class},
                {BankContract.class},
                {Bill.class},
                {BillAccountDetail.class},
                {BillDetail.class},
                {BillRequest.class},
                {BillResponse.class},
                {BusinessAccountDetails.class},
                {BusinessAccountSubLedger.class},
                {BusinessDetails.class},
                {BusinessDetailsRequest.class},
                {BusinessDetailsRequestInfo.class},
                {BusinessDetailsResponse.class},
                {ChartOfAccount.class},
                {ChartOfAccountDetailContract.class},
                {CollectionPayment.class},
                {CollectionPaymentDetail.class},
                {CollectionPaymentRequest.class},
                {CollectionPaymentResponse.class},
                {CollectionsResponseInfo.class},
                {FundContract.class},
                {GatewayStatus.class},
                {IdGenerationRequest.class},
                {IdGenerationResponse.class},
                {IdRequest.class},
                {IdResponse.class},
                {Instrument.class},
                {InstrumentStatus.class},
                {InstrumentType.class},
                {InstrumentTypeProperty.class},
                {InstrumentVoucher.class},
                {OnlinePayment.class},
                {Pagination.class},
                {PaginationContract.class},
                {PgDetail.class},
                {PgDetailRequest.class},
                {PgDetailResponse.class},
                {Receipt.class},
                {ReceiptReq.class},
                {ReceiptRes.class},
                {SurrenderReason.class},
                {TaxAndPayment.class},
                {Transaction.class},
                {TransactionDump.class},
                {TransactionDumpRequest.class},
                {TransactionRequest.class},
                {WorkFlowDetailsResponse.class},
                {WorkflowDetailsRequest.class},
        });
    }

    @Test
    public void exerciseGettersSettersAndEquals() throws Exception {
        BeanExercise.exercise(modelClass);
        org.junit.Assert.assertNotNull(modelClass);
    }
}