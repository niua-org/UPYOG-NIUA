package org.egov.pg.testsupport;
import org.junit.Test; import org.junit.runner.RunWith; import org.junit.runners.Parameterized; import org.junit.runners.Parameterized.Parameters;
import org.egov.pg.models.AccountCodePurpose;
import org.egov.pg.models.AccountCodePurposeContract;
import org.egov.pg.models.AccountDetailTypeContract;
import org.egov.pg.models.AuditDetails;
import org.egov.pg.models.AuditableContract;
import org.egov.pg.models.Bank;
import org.egov.pg.models.BankAccount;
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
import org.egov.pg.models.ChartOfAccount;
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
import org.egov.pg.service.gateways.nttdata.NttdataResponse;
import org.egov.pg.service.gateways.paygov.PayGovGatewayStatusResponse;
import org.egov.pg.service.gateways.payu.PayuResponse;
import org.egov.pg.web.models.ResponseInfo;
import org.egov.pg.web.models.SMSRequest;
import org.egov.pg.web.models.TransactionCreateResponse;
import org.egov.pg.web.models.TransactionResponse;
import org.egov.pg.web.models.UserInfo;
import org.egov.pg.web.models.UserResponse;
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
  @Test public void coverBeanBranches() throws Exception { BeanExercise.exercise(clazz); ReflectiveEqualsBranchCoverage.cover(clazz); }
}
