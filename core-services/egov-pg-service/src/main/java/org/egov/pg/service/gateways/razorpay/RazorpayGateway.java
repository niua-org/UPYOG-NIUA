package org.egov.pg.service.gateways.razorpay;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.Gateway;
import org.egov.pg.utils.Utils;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class RazorpayGateway implements Gateway {

    private static final String GATEWAY_NAME = "RAZORPAY";

    private final String keyId;
    private final String keySecret;
    private final String orderUrl;
    private final String checkoutUrl;
    private final boolean active;
    private final String redirectUrl;
    private final String originalReturnUrlKey;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Autowired
    public RazorpayGateway(RestTemplate restTemplate, Environment environment, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;

        this.active = Boolean.parseBoolean(environment.getRequiredProperty("razorpay.active"));
        this.keyId = environment.getRequiredProperty("razorpay.key.id");
        this.keySecret = environment.getRequiredProperty("razorpay.key.secret");
        this.orderUrl = environment.getRequiredProperty("razorpay.url.order");
        this.checkoutUrl = environment.getRequiredProperty("razorpay.url.checkout");
        this.redirectUrl = environment.getRequiredProperty("razorpay.redirect.url");
        this.originalReturnUrlKey = environment.getRequiredProperty("razorpay.original.return.url.key");
    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {
        try {
            generateRedirectFormData(transaction);
            return URI.create(checkoutUrl);
        } catch (CustomException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Razorpay order creation failed", e);
            throw new CustomException("ORDER_CREATION_FAILED", "Failed to create Razorpay order");
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public String generateRedirectFormData(Transaction transaction) {
        try {
            String orderId = createRazorpayOrder(transaction);

            Map<String, Object> options = transaction.getAdditionalDetails() == null ? new HashMap<>()
                    : (Map<String, Object>) transaction.getAdditionalDetails();
            options.put("key", keyId);
            String amtAsPaise = Utils.formatAmtAsPaise(transaction.getTxnAmount());
            options.put("amount", amtAsPaise);
            options.put("currency", "INR");
            options.put("order_id", orderId);
            options.put("name", "HDFC Collect Now");
            options.put("description", transaction.getModule());

            Map<String, String> prefill = new HashMap<>();
            prefill.put("email", transaction.getUser().getEmailId());
            prefill.put("contact", transaction.getUser().getMobileNumber());
            options.put("prefill", prefill);

            Map<String, String> notes = new HashMap<>();
            notes.put("transaction_id", transaction.getTxnId());
            options.put("notes", notes);

            String originalReturnUrl = transaction.getCallbackUrl();
            String callbackUrl = UriComponentsBuilder.fromHttpUrl(redirectUrl)
                    .queryParam(originalReturnUrlKey, originalReturnUrl)
                    .queryParam(PgConstants.PG_TXN_IN_LABEL, transaction.getTxnId())
                    .build()
                    .encode()
                    .toUriString();

            options.put("callback_url", callbackUrl);
            transaction.setAdditionalDetails(options);
            String data = Utils.convertObjectToString(objectMapper, options);
            log.info("Razorpay checkout data: {}", data);

            return data;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to generate Razorpay form data", e);
            throw new CustomException("FORM_DATA_GENERATION_FAILED", "Failed to generate checkout data");
        }
    }

    private String createRazorpayOrder(Transaction transaction) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBasicAuth(keyId, keySecret);

            Map<String, Object> orderRequest = new HashMap<>();
            String amtAsPaise = Utils.formatAmtAsPaise(transaction.getTxnAmount());
            orderRequest.put("amount", amtAsPaise);
            orderRequest.put("currency", "INR");
            orderRequest.put("receipt", transaction.getTxnId());
            orderRequest.put("payment_capture", 1);

            log.info("Razorpay order creation request: {}", orderRequest);
            HttpEntity<Map<String, Object>> request = new HttpEntity<>(orderRequest, headers);
            ResponseEntity<RazorpayOrderResponse> response = restTemplate.postForEntity(orderUrl, request,
                    RazorpayOrderResponse.class);
            log.info("Razorpay order creation response: {}", response);
            if (response.getBody() != null) {
                return response.getBody().getId();
            }
            throw new CustomException("ORDER_CREATION_FAILED", "Failed to create Razorpay order");
        } catch (RestClientException e) {
            log.error("Failed to create Razorpay order", e);
            throw new CustomException("ORDER_CREATION_FAILED", "Failed to create Razorpay order");
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        try {
            Map<String, Object> additionalDetails = objectMapper.convertValue(currentStatus.getAdditionalDetails(),
                    Map.class);
            String orderId = additionalDetails.get("order_id").toString();
            log.info("Fetching Razorpay payment status for Order ID: {}", orderId);

            HttpHeaders headers = new HttpHeaders();
            headers.setBasicAuth(keyId, keySecret);
            HttpEntity<Void> request = new HttpEntity<>(headers);

            String orderStatusUrl = orderUrl + "/" + orderId;
            ResponseEntity<RazorpayPaymentResponse> response = restTemplate.exchange(orderStatusUrl,
                    org.springframework.http.HttpMethod.GET, request, RazorpayPaymentResponse.class);

            log.info("Razorpay payment fetch response: {}", response);

            return transformRawResponse(response.getBody(), currentStatus);

        } catch (RestClientException | IllegalArgumentException e) {
            log.error("Unable to fetch status from Razorpay gateway", e);
            throw new CustomException("UNABLE_TO_FETCH_STATUS", "Unable to fetch status from Razorpay gateway");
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
        return "razorpay_payment_id";
    }

    private Transaction transformRawResponse(RazorpayPaymentResponse resp, Transaction currentStatus) {
        Transaction.TxnStatusEnum status = Transaction.TxnStatusEnum.PENDING;

        if ("captured".equalsIgnoreCase(resp.getStatus())) {
            status = Transaction.TxnStatusEnum.SUCCESS;
        } else if ("failed".equalsIgnoreCase(resp.getStatus())) {
            status = Transaction.TxnStatusEnum.FAILURE;
        } else if ("paid".equalsIgnoreCase(resp.getStatus())) {
            status = Transaction.TxnStatusEnum.SUCCESS;
        }

        return Transaction.builder()
                .txnId(currentStatus.getTxnId())
                .txnAmount(Utils.formatAmtAsRupee(String.valueOf(resp.getAmount() / 100)))
                .txnStatus(status)
                .gatewayTxnId(resp.getId())
                .gatewayPaymentMode(resp.getMethod())
                .gatewayStatusCode(resp.getStatus())
                .gatewayStatusMsg(resp.getDescription())
                .responseJson(resp)
                .build();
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