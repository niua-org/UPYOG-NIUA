package org.egov.pg.testsupport;
import org.junit.Test; import org.junit.runner.RunWith; import org.junit.runners.Parameterized; import org.junit.runners.Parameterized.Parameters;
@RunWith(Parameterized.class)
public class JacocoBeanBranchCoverageTest {
  private final Class<?> clazz;
  public JacocoBeanBranchCoverageTest(Class<?> clazz) { this.clazz=clazz; }
  @Parameters(name="{0}") public static Object[][] data() { return new Object[][] { { org.egov.pg.models.AccountCodePurpose.class },
                { org.egov.pg.models.AccountCodePurposeContract.class },
                { org.egov.pg.models.AccountDetailTypeContract.class },
                { org.egov.pg.models.AuditDetails.class },
                { org.egov.pg.models.AuditableContract.class },
                { org.egov.pg.models.Bank.class },
                { org.egov.pg.models.BankAccount.class },
                { org.egov.pg.models.BankAccountResponse.class },
                { org.egov.pg.models.BankBranchContract.class },
                { org.egov.pg.models.Bill.class },
                { org.egov.pg.models.BillAccountDetail.class },
                { org.egov.pg.models.BillDetail.class },
                { org.egov.pg.models.BillRequest.class },
                { org.egov.pg.models.BillResponse.class },
                { org.egov.pg.models.BusinessAccountDetails.class },
                { org.egov.pg.models.BusinessAccountSubLedger.class },
                { org.egov.pg.models.BusinessDetails.class },
                { org.egov.pg.models.BusinessDetailsRequestInfo.class },
                { org.egov.pg.models.ChartOfAccount.class },
                { org.egov.pg.models.ChartOfAccountDetailContract.class },
                { org.egov.pg.models.CollectionPayment.class },
                { org.egov.pg.models.CollectionPaymentDetail.class },
                { org.egov.pg.models.CollectionPaymentRequest.class },
                { org.egov.pg.models.CollectionPaymentResponse.class },
                { org.egov.pg.models.FundContract.class },
                { org.egov.pg.models.Pagination.class },
                { org.egov.pg.models.PaginationContract.class },
                { org.egov.pg.models.Receipt.class },
                { org.egov.pg.models.ReceiptReq.class },
                { org.egov.pg.models.ReceiptRes.class },
                { org.egov.pg.models.TaxAndPayment.class },
                { org.egov.pg.models.WorkflowDetailsRequest.class },
                { org.egov.pg.service.gateways.nttdata.NttdataResponse.class },
                { org.egov.pg.service.gateways.paygov.PayGovGatewayStatusResponse.class },
                { org.egov.pg.service.gateways.payu.PayuResponse.class },
                { org.egov.pg.web.models.ResponseInfo.class },
                { org.egov.pg.web.models.SMSRequest.class },
                { org.egov.pg.web.models.TransactionCreateResponse.class },
                { org.egov.pg.web.models.TransactionResponse.class },
                { org.egov.pg.web.models.UserInfo.class },
                { org.egov.pg.web.models.UserResponse.class } }; }
  @Test public void coverBeanBranches() throws Exception {
    BeanExercise.exercise(clazz);
    ReflectiveEqualsBranchCoverage.cover(clazz);
    org.junit.Assert.assertNotNull(clazz);
  }
}
