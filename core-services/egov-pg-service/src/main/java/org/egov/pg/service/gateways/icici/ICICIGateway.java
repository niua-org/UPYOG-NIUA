package org.egov.pg.service.gateways.icici;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.models.Transaction.TxnStatusEnum;
import org.egov.pg.service.Gateway;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * Gateway implementation for ICICI Bank payment integration.
 */
@Service
@Slf4j
public class ICICIGateway implements Gateway {

    private static final String GATEWAY_NAME = "ICICI";
    private static final String CURRENCY_CODE = "356";
    private static final String MERCHANT_TXN_NO = "merchantTxnNo";
    private static final String RESPONSE_CODE_SUCCESS = "R1000";

    private final String secureSecret;
    private final String merchantId;
    private final String initiateSaleUrl;
    private final String statusCheckUrl;
    private final String redirectUrl;
    private final String aggregatorId;
    private final String originalReturnUrlKey;
    private final boolean active;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Autowired
    public ICICIGateway(Environment environment, ObjectMapper objectMapper, RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;

        this.active = Boolean.valueOf(environment.getRequiredProperty("icici.active"));
        this.merchantId = environment.getRequiredProperty("icici.merchant.id");
        this.secureSecret = environment.getRequiredProperty("icici.merchant.secret.key");
        this.initiateSaleUrl = environment.getRequiredProperty("icici.gateway.url");
        this.statusCheckUrl = environment.getRequiredProperty("icici.gateway.url.status");
        this.redirectUrl = environment.getRequiredProperty("icici.redirect.url");
        this.aggregatorId = environment.getRequiredProperty("icici.aggregator.id");
        this.originalReturnUrlKey = environment.getRequiredProperty("icici.original.return.url.key");
    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {
        try {
            log.info("ICICI request transaction: {}", transaction);
            Map<String, Object> request = buildInitiateSaleRequest(transaction);

            String secureHash = ICICIUtils.generateSecureHash(request, secureSecret);
            request.put("secureHash", secureHash);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(Arrays.asList(MediaType.APPLICATION_JSON, MediaType.APPLICATION_OCTET_STREAM));

            log.info("ICICI request : {}", request);
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);
            log.info("ICICI INITIATE_SALE_URL: {}", initiateSaleUrl);
            ResponseEntity<byte[]> response = restTemplate.exchange(initiateSaleUrl, HttpMethod.POST, entity,
                    byte[].class);
            log.info("ICICI Response: {}", response);
            byte[] responseBytes = response.getBody();

            if (responseBytes == null || responseBytes.length == 0) {
                throw new CustomException("ICICI_EMPTY_RESPONSE", "Empty response from ICICI");
            }

            String responseString = new String(responseBytes, StandardCharsets.UTF_8);
            log.info("ICICI raw response: {}", responseString);

            Map<String, Object> responseBody = objectMapper.readValue(responseString,
                    new TypeReference<Map<String, Object>>() {
                    });

            log.info("ICICI initiate sale response: {}", responseBody);

            String responseCode = String.valueOf(responseBody.get("responseCode"));

            if (!RESPONSE_CODE_SUCCESS.equals(responseCode)) {
                throw new CustomException("ICICI_INIT_FAILED",
                        "ICICI payment initiation failed : " + responseBody);
            }

            String redirectUri = (String) responseBody.get("redirectURI");
            String tranCtx = (String) responseBody.get("tranCtx");

            if (redirectUri == null || tranCtx == null) {
                throw new CustomException("ICICI_INVALID_RESPONSE",
                        "Missing redirectURI or tranCtx in ICICI response");
            }

            return UriComponentsBuilder.fromHttpUrl(redirectUri).queryParam("tranCtx", tranCtx).build().toUri();

        } catch (CustomException ex) {
            throw ex;
        } catch (RestClientException | JsonProcessingException ex) {
            log.info("Error while generating ICICI redirect URI", ex);
            throw new CustomException("ICICI_INIT_FAILED", "ICICI payment initiation failed");
        }
    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        try {
            Map<String, Object> request = new HashMap<>();

            request.put("merchantId", merchantId);
            request.put("aggregatorID", aggregatorId);
            request.put(MERCHANT_TXN_NO, currentStatus.getTxnId());
            request.put("originalTxnNo", currentStatus.getTxnId());
            request.put("transactionType", "STATUS");

            String secureHash = ICICIUtils.generateSecureHash(request, secureSecret);
            request.put("secureHash", secureHash);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setAccept(Arrays.asList(MediaType.APPLICATION_JSON, MediaType.APPLICATION_OCTET_STREAM));

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(request, headers);

            ResponseEntity<byte[]> response = restTemplate.exchange(statusCheckUrl, HttpMethod.POST, entity,
                    byte[].class);

            byte[] responseBytes = response.getBody();

            if (responseBytes == null || responseBytes.length == 0) {
                throw new CustomException("ICICI_EMPTY_RESPONSE", "Empty response from ICICI");
            }

            String responseString = new String(responseBytes, StandardCharsets.UTF_8);

            Map<String, Object> responseBody = objectMapper.readValue(responseString,
                    new TypeReference<Map<String, Object>>() {
                    });

            currentStatus.setGatewayTxnId((String) responseBody.get("txnID"));
            currentStatus.setGatewayStatusCode((String) responseBody.get("txnResponseCode"));
            currentStatus.setGatewayStatusMsg((String) responseBody.get("txnRespDescription"));
            currentStatus.setTxnAmount((String) responseBody.get("amount"));
            currentStatus.setResponseJson(objectMapper.writeValueAsString(responseBody));

            String txnStatus = (String) responseBody.get("txnStatus");
            log.info("ICICI Transaction Status: {}", txnStatus);
            if ("SUC".equalsIgnoreCase(txnStatus)) {
                currentStatus.setTxnStatus(TxnStatusEnum.SUCCESS);
            } else if ("FAIL".equalsIgnoreCase(txnStatus) || "REJ".equalsIgnoreCase(txnStatus)) {
                currentStatus.setTxnStatus(TxnStatusEnum.FAILURE);
            } else {
                currentStatus.setTxnStatus(TxnStatusEnum.PENDING);
            }

            return currentStatus;

        } catch (CustomException ex) {
            throw ex;
        } catch (RestClientException | JsonProcessingException ex) {
            log.info("Error while fetching ICICI payment status:{}", ex);
            throw new CustomException("ICICI_STATUS_FAILED", "ICICI payment status fetch failed");
        }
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
        return MERCHANT_TXN_NO;
    }

    @Override
    public String generateRedirectFormData(Transaction transaction) {
        return null;
    }

    @Override
    public Refund initiateRefund(Refund refundTxn) {
        throw new CustomException("NOT_IMPLEMENTED", "Method not Implemented");
    }

    @Override
    public Refund fetchRefundStatus(Refund refundRequest) {
        throw new CustomException("NOT_IMPLEMENTED", "Method not Implemented");
    }

    private Map<String, Object> buildInitiateSaleRequest(Transaction transaction) {
        log.info("request transaction :{}", transaction);
        Map<String, Object> request = new HashMap<>();

        request.put("merchantId", merchantId);
        request.put("aggregatorID", aggregatorId);
        request.put(MERCHANT_TXN_NO, transaction.getTxnId());
        request.put("amount",
                new BigDecimal(transaction.getTxnAmount()).setScale(2, RoundingMode.HALF_UP).toString());
        request.put("currencyCode", CURRENCY_CODE);
        request.put("payType", "0");
        request.put("customerEmailID", transaction.getUser().getEmailId());
        request.put("transactionType", "SALE");

        String icicReturnUrl = UriComponentsBuilder.fromHttpUrl(redirectUrl)
                .queryParam(originalReturnUrlKey, transaction.getCallbackUrl())
                .build()
                .toUriString();

        log.info("ICICI returnURL (wrapped) = {}", icicReturnUrl);

        request.put("returnURL", icicReturnUrl);
        request.put("txnDate", ICICIUtils.getCurrentTxnDate());
        request.put("customerMobileNo", transaction.getUser().getMobileNumber());
        request.put("customerName", transaction.getUser().getName());
        request.put("addlParam1", transaction.getProductInfo());
        request.put("addlParam2", transaction.getModule());

        log.info("request:{}", request);
        return request;
    }

}