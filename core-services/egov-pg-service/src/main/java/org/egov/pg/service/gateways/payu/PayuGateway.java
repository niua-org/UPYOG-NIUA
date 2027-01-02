package org.egov.pg.service.gateways.payu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.Gateway;
import org.egov.pg.utils.Utils;
import org.egov.tracer.model.CustomException;
import org.egov.tracer.model.ServiceCallException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Objects;

import static java.util.Objects.isNull;

@Service
@Slf4j
public class PayuGateway implements Gateway {

    private static final String GATEWAY_NAME = "PAYU";
    private static final String PARAM_TXN_ID = "txnid";
    private static final String PARAM_AMOUNT = "amount";
    private static final String PARAM_PRODUCT_INFO = "productinfo";
    private static final String PARAM_FIRST_NAME = "firstname";
    private static final String PARAM_EMAIL = "email";
    private final String merchantKey;
    private final String merchantSalt;
    private final String merchantUrlPay;
    private final String merchantUrlStatus;
    private final String merchantPathPay;
    private final String merchantPathStatus;
    private final boolean active;

    private RestTemplate restTemplate;
    private ObjectMapper objectMapper;

    @Autowired
    public PayuGateway(RestTemplate restTemplate, Environment environment, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
        this.active = Boolean.valueOf(environment.getRequiredProperty("payu.active"));
        this.merchantKey = environment.getRequiredProperty("payu.merchant.key");
        this.merchantSalt = environment.getRequiredProperty("payu.merchant.salt");
        this.merchantUrlPay = environment.getRequiredProperty("payu.url");
        this.merchantUrlStatus = environment.getRequiredProperty("payu.url.status");
        this.merchantPathPay = environment.getRequiredProperty("payu.path.pay");
        this.merchantPathStatus = environment.getRequiredProperty("payu.path.status");
    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {

        String hashSequence = "key|" + PARAM_TXN_ID + "|" + PARAM_AMOUNT + "|" + PARAM_PRODUCT_INFO + "|" + PARAM_FIRST_NAME + "|" + PARAM_EMAIL + "|||||||||||";
        hashSequence = hashSequence.concat(merchantSalt);
        hashSequence = hashSequence.replace("key", merchantKey);
        hashSequence = hashSequence.replace(PARAM_TXN_ID, transaction.getTxnId());
        hashSequence = hashSequence.replace(PARAM_AMOUNT, Utils.formatAmtAsRupee(transaction.getTxnAmount()));
        hashSequence = hashSequence.replace(PARAM_PRODUCT_INFO, transaction.getProductInfo());
        hashSequence = hashSequence.replace(PARAM_FIRST_NAME, transaction.getUser().getName());
        hashSequence = hashSequence.replace(PARAM_EMAIL, Objects.toString(transaction.getUser().getEmailId(), ""));

        String hash = hashCal(hashSequence);

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("key", merchantKey);
        params.add(PARAM_TXN_ID, transaction.getTxnId());
        params.add(PARAM_AMOUNT, Utils.formatAmtAsRupee(transaction.getTxnAmount()));
        params.add(PARAM_PRODUCT_INFO, transaction.getProductInfo());
        params.add(PARAM_FIRST_NAME, transaction.getUser().getName());
        params.add(PARAM_EMAIL, Objects.toString(transaction.getUser().getEmailId(), ""));
        params.add("phone", transaction.getUser().getMobileNumber());
        params.add("surl", transaction.getCallbackUrl());
        params.add("furl", transaction.getCallbackUrl());
        params.add("hash", hash);

        UriComponents uriComponents = UriComponentsBuilder.newInstance().scheme("https").host(merchantUrlPay).path
                (merchantPathPay).build();

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(params, headers);

            URI redirectUri = restTemplate.postForLocation(
                    uriComponents.toUriString(), entity
            );

            if(isNull(redirectUri))
                throw new CustomException("PAYU_REDIRECT_URI_GEN_FAILED", "Failed to generate redirect URI");
            else
                return redirectUri;

        } catch (RestClientException e){
            log.error("Unable to retrieve redirect URI from gateway", e);
            throw new ServiceCallException( "Redirect URI generation failed, invalid response received from gateway");
        }
    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        PayuResponse resp = objectMapper.convertValue(params, PayuResponse.class);
        if( ! isNull(resp.getHash()) && ! isNull(resp.getStatus()) && ! isNull(resp.getTxnid()) && ! isNull(resp.getAmount())
                && !isNull(resp.getProductinfo()) && !isNull(resp.getFirstname()) ){
            resp.setTransactionAmount(resp.getAmount());
            String checksum = resp.getHash();

            String hashSequence = "SALT|status||||||udf5|udf4|udf3|udf2|udf1|" + PARAM_EMAIL + "|" + PARAM_FIRST_NAME + "|" + PARAM_PRODUCT_INFO + "|" + PARAM_AMOUNT + "|" + PARAM_TXN_ID + "|";
            hashSequence = hashSequence.concat(merchantKey);
            hashSequence = hashSequence.replace("SALT", merchantSalt);
            hashSequence = hashSequence.replace("status", resp.getStatus());
            hashSequence = hashSequence.replace("udf5", resp.getUdf5());
            hashSequence = hashSequence.replace("udf4", resp.getUdf4());
            hashSequence = hashSequence.replace("udf3", resp.getUdf3());
            hashSequence = hashSequence.replace("udf2", resp.getUdf2());
            hashSequence = hashSequence.replace("udf1", resp.getUdf1());
            hashSequence = hashSequence.replace(PARAM_EMAIL, resp.getEmail());
            hashSequence = hashSequence.replace(PARAM_FIRST_NAME, resp.getFirstname());
            hashSequence = hashSequence.replace(PARAM_PRODUCT_INFO, resp.getProductinfo());
            hashSequence = hashSequence.replace(PARAM_AMOUNT, resp.getTransactionAmount());
            hashSequence = hashSequence.replace(PARAM_TXN_ID, resp.getTxnid());
            String hash = hashCal(hashSequence);

            if(checksum.equalsIgnoreCase(hash)){
                Transaction txn = transformRawResponse(resp, currentStatus);
                if (txn.getTxnStatus().equals(Transaction.TxnStatusEnum.PENDING) || txn.getTxnStatus().equals(Transaction.TxnStatusEnum.FAILURE)) {
                    return txn;
                }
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
        return PARAM_TXN_ID;
    }


    private Transaction transformRawResponse(PayuResponse resp, Transaction currentStatus) {

        Transaction.TxnStatusEnum status;

        String gatewayStatus = resp.getStatus();

        if (gatewayStatus.equalsIgnoreCase("success")) {
            status = Transaction.TxnStatusEnum.SUCCESS;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(resp.getTransactionAmount())
                    .txnStatus(status)
                    .gatewayTxnId(resp.getMihpayid())
                    .gatewayPaymentMode(resp.getMode())
                    .gatewayStatusCode(resp.getUnmappedstatus())
                    .gatewayStatusMsg(resp.getStatus())
                    .responseJson(resp)
                    .build();
        } else if (gatewayStatus.equalsIgnoreCase("pending")) {
            status = Transaction.TxnStatusEnum.PENDING;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(resp.getTransactionAmount())
                    .txnStatus(status)
                    .gatewayTxnId(resp.getMihpayid())
                    .gatewayStatusMsg(resp.getStatus())
                    .responseJson(resp)
                    .build();
        } else {
            status = Transaction.TxnStatusEnum.FAILURE;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(resp.getTransactionAmount())
                    .txnStatus(status)
                    .gatewayTxnId(resp.getMihpayid())
                    .gatewayStatusCode(resp.getErrorCode())
                    .gatewayStatusMsg(resp.getErrorMessage())
                    .responseJson(resp)
                    .build();
        }

    }

    private Transaction fetchStatusFromGateway(Transaction currentStatus) {

        String txnRef = currentStatus.getTxnId();
        String hash = hashCal(merchantKey + "|"
                + "verify_payment" + "|"
                + txnRef + "|"
                + merchantSalt);


        MultiValueMap<String, String> queryParams = new LinkedMultiValueMap<>();
        queryParams.add("form", "2");

        UriComponents uriComponents = UriComponentsBuilder.newInstance().scheme("https").host(merchantUrlStatus).path
                (merchantPathStatus).queryParams(queryParams).build();

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            params.add("key", merchantKey);
            params.add("command", "verify_payment");
            params.add("hash", hash);
            params.add("var1", txnRef);

            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(params, headers);

            ResponseEntity<String> response = restTemplate.postForEntity(uriComponents.toUriString(), entity, String.class);

            log.info(response.getBody());

            JsonNode payuRawResponse = objectMapper.readTree(response.getBody());
            JsonNode status = payuRawResponse.path("transaction_details").path(txnRef);

            if(status.isNull())
                throw new CustomException("FAILED_TO_FETCH_STATUS_FROM_GATEWAY",
                        "Unable to fetch status from payment gateway for txnid: "+ currentStatus.getTxnId());
            PayuResponse payuResponse = objectMapper.treeToValue(status, PayuResponse.class);

            return transformRawResponse(payuResponse, currentStatus);

        }catch (RestClientException | IOException e){
            log.error("Unable to fetch status from payment gateway for txnid: "+ currentStatus.getTxnId(), e);
            throw new ServiceCallException("Error occurred while fetching status from payment gateway");
        }
    }

    private String hashCal(String str) {
        byte[] hashSequence = str.getBytes();
        StringBuilder hexString = new StringBuilder();
        try {
            MessageDigest algorithm = MessageDigest.getInstance("SHA-512");
            algorithm.reset();
            algorithm.update(hashSequence);
            byte[] messageDigest = algorithm.digest();


            for (byte aMessageDigest : messageDigest) {
                String hex = Integer.toHexString(0xFF & aMessageDigest);
                if (hex.length() == 1) hexString.append("0");
                hexString.append(hex);
            }

        } catch (NoSuchAlgorithmException nsae) {
            log.error("Error occurred while generating hash "+str, nsae);
            throw new CustomException("CHECKSUM_GEN_FAILED", "Hash generation failed, gateway redirect URI " +
                    "cannot be generated");
        }

        return hexString.toString();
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