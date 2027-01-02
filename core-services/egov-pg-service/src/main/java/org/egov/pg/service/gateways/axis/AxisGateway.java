package org.egov.pg.service.gateways.axis;

import lombok.extern.slf4j.Slf4j;

import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.Gateway;
import org.egov.pg.utils.Utils;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.egov.pg.constants.TransactionAdditionalFields.BANK_ACCOUNT_NUMBER;

/**
 * AXIS Gateway implementation
 */
@Component
@Slf4j
public class AxisGateway implements Gateway {

    private static final String GATEWAY_NAME = "AXIS";
    private static final String VPC_MERCH_TXN_REF = "vpc_MerchTxnRef";
    private static final String VPC_AMOUNT = "vpc_Amount";
    private static final String VPC_SECURE_HASH = "vpc_SecureHash";
    private static final String VPC_TRANSACTION_NO = "vpc_TransactionNo";

    private final String merchantUrlPay;
    private final String merchantUrlStatus;
    private final String merchantId;
    private final String secureSecret;
    private final String amaUser;
    private final String amaPwd;

    private final String vpcAccessCode;
    private final String vpcVersion;
    private final String vpcCommandPay;
    private final String vpcCommandStatus;

    private final String locale;
    private final String currency;

    private final RestTemplate restTemplate;

    private final boolean active;

    @Autowired
    public AxisGateway(RestTemplate restTemplate, Environment environment) {
        this.restTemplate = restTemplate;

        active = Boolean.valueOf(environment.getRequiredProperty("axis.active"));
        currency = environment.getRequiredProperty("axis.currency");
        locale = environment.getRequiredProperty("axis.locale");
        merchantId = environment.getRequiredProperty("axis.merchant.id");
        secureSecret = environment.getRequiredProperty("axis.merchant.secret.key");
        amaUser = environment.getRequiredProperty("axis.merchant.user");
        amaPwd = environment.getRequiredProperty("axis.merchant.pwd");
        vpcAccessCode = environment.getRequiredProperty("axis.merchant.access.code");
        vpcVersion = environment.getRequiredProperty("axis.merchant.vpc.version");
        vpcCommandPay = environment.getRequiredProperty("axis.merchant.vpc.command.pay");
        vpcCommandStatus = environment.getRequiredProperty("axis.merchant.vpc.command.status");
        merchantUrlPay = environment.getRequiredProperty("axis.url.debit");
        merchantUrlStatus = environment.getRequiredProperty("axis.url.status");
    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {

        Map<String, String> fields = new HashMap<>();
        fields.put("vpc_Version", vpcVersion);
        fields.put("vpc_Command", vpcCommandPay);
        fields.put("vpc_AccessCode", vpcAccessCode);
        fields.put("vpc_Merchant", merchantId);
        fields.put("vpc_Locale", locale);
        fields.put("vpc_Currency", currency);
        fields.put("vpc_ReturnURL", transaction.getCallbackUrl());
        fields.put(VPC_MERCH_TXN_REF, transaction.getTxnId());
        fields.put("vpc_OrderInfo", (String) transaction.getAdditionalFields().get(BANK_ACCOUNT_NUMBER));
        fields.put(VPC_AMOUNT, String.valueOf(Utils.formatAmtAsPaise(transaction.getTxnAmount())));

        String secureHash = AxisUtils.shaHashAllFields(fields, secureSecret);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        fields.forEach(params::add);

        params.add(VPC_SECURE_HASH, secureHash);
        String encryptionType = "SHA256";
        params.add("vpc_SecureHashType", encryptionType);

        UriComponents uriComponents = UriComponentsBuilder.fromHttpUrl(merchantUrlPay).queryParams
                (params).build().encode();

        return uriComponents.toUri();
    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        String checksum = params.get(VPC_SECURE_HASH);
        params.remove(VPC_SECURE_HASH);
        params.remove("vpc_SecureHashType");

        if (StringUtils.hasText(checksum)
                && checksum.equals(AxisUtils.shaHashAllFields(params, secureSecret))) {
            MultiValueMap<String, String> resp = new LinkedMultiValueMap<>();
            params.forEach(resp::add);
            Transaction txn = transformRawResponse(resp, currentStatus);
            if (txn.getTxnStatus().equals(Transaction.TxnStatusEnum.PENDING) || txn.getTxnStatus().equals(Transaction.TxnStatusEnum.FAILURE)) {
                return txn;
            }
        }

        return fetchStatusFromGateway(currentStatus);

    }

    @Override
    public boolean isActive() {
        return active;
    }

    @Override
    public String gatewayName() {
        return GATEWAY_NAME;
    }

    @Override
    public String transactionIdKeyInResponse() {
        return VPC_MERCH_TXN_REF;
    }

    private Transaction fetchStatusFromGateway(Transaction currentStatus) {
        Map<String, String> fields = new HashMap<>();

        String txnRef = StringUtils.hasText(currentStatus.getModule()) ? currentStatus.getModule() + "-" +currentStatus.getTxnId() :
                currentStatus.getTxnId();

        fields.put("vpc_Version", vpcVersion);
        fields.put("vpc_Command", vpcCommandStatus);
        fields.put("vpc_AccessCode", vpcAccessCode);
        fields.put("vpc_Merchant", merchantId);
        fields.put(VPC_MERCH_TXN_REF, txnRef);
        fields.put("vpc_User", amaUser);
        fields.put("vpc_Password", amaPwd);

        MultiValueMap<String, String> queryParams = new LinkedMultiValueMap<>();
        fields.forEach(queryParams::add);

        UriComponents uriComponents = UriComponentsBuilder.fromHttpUrl(merchantUrlStatus).queryParams
                (queryParams).build().encode();

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(uriComponents.toUriString(), "", String.class);

            log.info(response.getBody());

            Map<String, List<String>> responseParams = AxisUtils.splitQuery(response.getBody());

            log.info(responseParams.toString());

            return transformRawResponse(responseParams, currentStatus);
        }catch (RestClientException e){
            log.error("Unable to fetch status from payment gateway for txnid: "+ currentStatus.getTxnId(), e);
            throw new ServiceCallException("Error occurred while fetching status from payment gateway");
        }
    }

    private Transaction transformRawResponse(Map<String, List<String>> resp, Transaction currentStatus) {

        Transaction.TxnStatusEnum status;


        String respMsg = "";
        List<String> respCodeList = resp.get("vpc_TxnResponseCode");
        if(Objects.isNull(respCodeList) || respCodeList.isEmpty()){
            log.error("Transaction not found in the payment gateway");
            return currentStatus;
        }

        String respCode = respCodeList.get(0);

        switch (respCode) {
            case "0":
                respMsg = "Transaction Successful";
                break;
            case "1":
                respMsg = "Transaction Declined";
                break;
            case "2":
                respMsg = "Bank Declined Transaction";
                break;
            case "3":
                respMsg = "No Reply from Bank";
                break;
            case "4":
                respMsg = "Expired Card";
                break;
            case "5":
                respMsg = "Insufficient Funds";
                break;
            case "6":
                respMsg = "Error Communicating with Bank";
                break;
            case "7":
                respMsg = "Payment Server detected an error";
                break;
            case "8":
                respMsg = "Transaction Type Not Supported";
                break;
            case "9":
                respMsg = "Bank declined transaction (Do not contact Bank)";
                break;
            case "A":
                respMsg = "Transaction Aborted";
                break;
            case "B":
                respMsg = "Transaction Declined - Contact the Bank";
                break;
            case "C":
                respMsg = "Transaction Cancelled";
                break;
            case "D":
                respMsg = "Deferred transaction has been received and is awaiting processing";
                break;
            case "E":
                respMsg = "Transaction Declined - Refer to card issuer";
                break;
            case "F":
                respMsg = "3-D Secure Authentication failed";
                break;
            case "I":
                respMsg = "Card Security Code verification failed";
                break;
            case "L":
                respMsg = "Shopping Transaction Locked (Please try the transaction again later)";
                break;
            case "M":
                respMsg = "Transaction Submitted (No response from acquirer)";
                break;
            case "N":
                respMsg = "Cardholder is not enrolled in Authentication scheme";
                break;
            case "P":
                respMsg = "Transaction has been received by the Payment Adaptor and is being processed";
                break;
            case "R":
                respMsg = "Transaction was not processed - Reached limit of retry attempts allowed";
                break;
            case "S":
                respMsg = "Duplicate SessionID";
                break;
            case "T":
                respMsg = "Address Verification Failed";
                break;
            case "U":
                respMsg = "Card Security Code Failed";
                break;
            case "V":
                respMsg = "Address Verification and Card Security Code Failed";
                break;
            case "?":
                respMsg = "Transaction status is unknown";
                break;
            default:
                respMsg = "Unable to be determined";
                break;
        }

        if (respCode.equalsIgnoreCase("0")) {
            status = Transaction.TxnStatusEnum.SUCCESS;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(Utils.convertPaiseToRupee(resp.get(VPC_AMOUNT).get(0)))
                    .txnStatus(status)
                    .gatewayTxnId(resp.get(VPC_TRANSACTION_NO).get(0))
                    .gatewayPaymentMode(resp.get("vpc_Card").get(0))
                    .gatewayStatusCode(respCode)
                    .gatewayStatusMsg(respMsg)
                    .responseJson(resp)
                    .build();
        } else if (respCode.equalsIgnoreCase("P")) {
            status = Transaction.TxnStatusEnum.PENDING;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(Utils.convertPaiseToRupee(resp.get(VPC_AMOUNT).get(0)))
                    .txnStatus(status)
                    .gatewayTxnId(resp.get(VPC_TRANSACTION_NO).get(0))
                    .gatewayStatusCode(respCode)
                    .gatewayStatusMsg(respMsg)
                    .responseJson(resp)
                    .build();
        } else {
            status = Transaction.TxnStatusEnum.FAILURE;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(Utils.convertPaiseToRupee(resp.get(VPC_AMOUNT).get(0)))
                    .txnStatus(status)
                    .gatewayTxnId(resp.get(VPC_TRANSACTION_NO).get(0))
                    .gatewayStatusCode(respCode)
                    .gatewayStatusMsg(respMsg)
                    .responseJson(resp)
                    .build();
        }


    }

    @Override
    public String generateRedirectFormData(Transaction transaction) {
        return null;
    }

	@Override
	public Refund initiateRefund(Refund refundTxn) {
		return null;
	}

	@Override
	public Refund fetchRefundStatus(Refund refundRequest) {
		return null;
	}

}