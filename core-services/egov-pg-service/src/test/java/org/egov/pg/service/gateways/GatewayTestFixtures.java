package org.egov.pg.service.gateways;

import org.egov.pg.constants.TransactionAdditionalFields;
import org.egov.pg.testsupport.TestApplicationProperties;
import org.egov.pg.models.Transaction;
import org.egov.pg.web.models.User;
import org.springframework.core.env.Environment;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
public final class GatewayTestFixtures {

    private GatewayTestFixtures() {
    }

    public static Environment environmentWith(Map<String, String> properties) {
        Environment environment = mock(Environment.class);
        properties.forEach((key, value) ->
                lenient().when(environment.getRequiredProperty(key)).thenReturn(value));
        return environment;
    }

    public static Transaction sampleTransaction() {
        User user = User.builder()
                .userName("citizen1")
                .name("Test User")
                .mobileNumber("9999999999")
                .emailId("test@example.com")
                .uuid("user-uuid-1")
                .tenantId("pb.amritsar")
                .build();

        Map<TransactionAdditionalFields, Object> additionalFields = new EnumMap<>(TransactionAdditionalFields.class);
        additionalFields.put(TransactionAdditionalFields.BANK_ACCOUNT_NUMBER, "1234567890");

        return Transaction.builder()
                .txnId("PG_TXN_001")
                .txnAmount("100")
                .billId("BILL001")
                .productInfo("Property Tax")
                .callbackUrl("https://upyog.niua.org/citizen/pay/return")
                .tenantId("pb.amritsar")
                .consumerCode("CC001")
                .module("PT")
                .user(user)
                .additionalFields(additionalFields)
                .build();
    }

    public static Map<String, String> paytmEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("paytm.active", "true");
        map.put("paytm.merchant.id", "MID123");
        map.put("paytm.merchant.secret.key", "testMerchantKey");
        map.put("paytm.merchant.industry.type", "Retail");
        map.put("paytm.merchant.channel.id", "WEB");
        map.put("paytm.merchant.website", "WEBSTAGING");
        map.put("paytm.url.debit", "https://securegw-stage.paytm.in/theia/processTransaction");
        map.put("paytm.url.status", "https://securegw-stage.paytm.in/merchant-status/getTxnStatus");
        return map;
    }

    public static Map<String, String> payuEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("payu.active", "true");
        map.put("payu.merchant.key", "gtKFFx");
        map.put("payu.merchant.salt", "eCwWELxi");
        map.put("payu.url", "test.payu.in");
        map.put("payu.url.status", "test.payu.in");
        map.put("payu.path.pay", "_payment");
        map.put("payu.path.status", "merchant/postservice.php");
        return map;
    }

    public static Map<String, String> phonepeEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("phonepe.active", "true");
        map.put("phonepe.merchant.id", "MERCHANT1");
        map.put("phonepe.merchant.secret.key", "phonepeSalt");
        map.put("phonepe.merchant.secret.index", "1");
        map.put("phonepe.merchant.host", "mercury-uat.phonepe.com");
        map.put("phonepe.url.debit", "/v3/debit");
        map.put("phonepe.url.status", "/v3/transaction");
        return map;
    }

    public static Map<String, String> axisEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("axis.active", "true");
        map.put("axis.currency", "INR");
        map.put("axis.locale", "en_IN");
        map.put("axis.merchant.id", "MERCHANT_AXIS");
        map.put("axis.merchant.secret.key", "0123456789ABCDEF0123456789ABCDEF");
        map.put("axis.merchant.user", "user");
        map.put("axis.merchant.pwd", "pwd");
        map.put("axis.merchant.access.code", "ACCESS1");
        map.put("axis.merchant.vpc.version", "1");
        map.put("axis.merchant.vpc.command.pay", "pay");
        map.put("axis.merchant.vpc.command.status", "queryDR");
        map.put("axis.url.debit", "https://migs.mastercard.com.au/vpcpay");
        map.put("axis.url.status", "https://migs.mastercard.com.au/vpcdps");
        return map;
    }

    public static Map<String, String> paygovEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("paygov.active", "true");
        map.put("paygov.messagetype", "0100");
        map.put("paygov.currency", "INR");
        map.put("paygov.merchant.id", "UATMERCHANT");
        map.put("paygov.merchant.secret.key", "paygovSecret");
        map.put("paygov.merchant.user", "user");
        map.put("paygov.merchant.pwd", "pwd");
        map.put("paygov.redirect.url", "https://example.org/pg-service/transaction/v1/_redirect");
        map.put("paygov.original.return.url.key", "originalreturnurl");
        map.put("paygov.gateway.status.url", "https://example.org/status");
        map.put("paygov.gateway.url", "https://example.org/gateway");
        map.put("paygov.dateformat", "dd-MM-yyyy HH:mm:ss");
        map.put("egov.default.citizen.url", "https://upyog.niua.org/citizen");
        return map;
    }

    public static Map<String, String> nttdataEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("nttdata.active", "true");
        map.put("nttdata.merchant.id", "317156");
        map.put("nttdata.merchant.checkout.host", "https://pgtest.atomtech.in/checkout");
        map.put("nttdata.gateway.url.atom", "https://paynetzuat.atomtech.in/ots/aipay/auth?");
        map.put("nttdata.gateway.url.status", "https://paynetzuat.atomtech.in/ots/payment/status?");
        map.put("nttdata.redirect.url", "https://example.org/pg-service/transaction/v1/_redirect");
        map.put("nttdata.original.return.url.key", "originalreturnurl");
        map.put("nttdata.refund.url", "https://paynetzuat.atomtech.in/ots/aipay/refund?");
        map.put("nttdata.refund.url.status", "https://paynetzuat.atomtech.in/ots/aipay/refund/status?");
        map.put("nttdata.merchant.api.credential", TestApplicationProperties.nttMerchantApiCredential());
        map.put("nttdata.refund.signature.hash.key", TestApplicationProperties.nttRefundSignatureHashKey());
        map.put("nttdata.auth.decrypt.key", TestApplicationProperties.nttAuthDecryptKey());
        map.put("nttdata.auth.encrypt.key", TestApplicationProperties.nttAuthEncryptKey());
        return map;
    }

    public static Map<String, String> iciciEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("icici.active", "true");
        map.put("icici.merchant.id", "ICICI_MID");
        map.put("icici.merchant.secret.key", "0123456789ABCDEF0123456789ABCDEF");
        map.put("icici.gateway.url", "https://example.org/icici/initiate");
        map.put("icici.gateway.url.status", "https://example.org/icici/status");
        map.put("icici.redirect.url", "https://example.org/pg-service/transaction/v1/_redirect");
        map.put("icici.aggregator.id", "AGG1");
        map.put("icici.original.return.url.key", "originalreturnurl");
        return map;
    }

    public static Map<String, String> razorpayEnv() {
        Map<String, String> map = new HashMap<>();
        map.put("razorpay.active", "true");
        map.put("razorpay.key.id", "rzp_test_key");
        map.put("razorpay.key.secret", "rzp_test_secret");
        map.put("razorpay.url.order", "https://api.razorpay.com/v1/orders");
        map.put("razorpay.url.payment", "https://api.razorpay.com/v1/payments");
        map.put("razorpay.url.checkout", "https://checkout.razorpay.com/v1/checkout.js");
        map.put("razorpay.redirect.url", "https://example.org/pg-service/transaction/v1/_redirect");
        map.put("razorpay.original.return.url.key", "originalreturnurl");
        return map;
    }
}