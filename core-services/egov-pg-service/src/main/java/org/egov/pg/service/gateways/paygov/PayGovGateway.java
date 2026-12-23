package org.egov.pg.service.gateways.paygov;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.pg.constants.PgConstants;
import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.repository.PgDetailRepository;
import org.egov.pg.service.Gateway;
import org.egov.pg.utils.Utils;
import org.egov.tracer.model.CustomException;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/**
 * PayGov Gateway implementation
 */
@Component
@Slf4j
public class PayGovGateway implements Gateway {

    private static final String unableToFetchStatusFromPayGovGateway = "Unable to fetch status from PayGov gateway";
    private static final String unableToFetchStatus = "UNABLE_TO_FETCH_STATUS";
    private static final String gatewayName = "paygov";
    private static final String txInputLogPrefix = "tx input ";
    private static final String fieldSeparator = "|";
    private static final String redirectRequestDateTimePattern = "dd-MM-yyyyHH:mm:SSS";

    private static final String messageTypeKey = "messageType";
    private static final String merchantIdKey = "merchantId";
    private static final String serviceIdKey = "serviceId";
    private static final String orderIdKey = "orderId";
    private static final String customerIdKey = "customerId";
    private static final String transactionAmountKey = "transactionAmount";
    private static final String currencyCodeKey = "currencyCode";
    private static final String requestDateTimeKey = "requestDateTime";
    private static final String successUrlKey = "successUrl";
    private static final String failUrlKey = "failUrl";
    private static final String additionalField1Key = "additionalField1";
    private static final String additionalField2Key = "additionalField2";
    private static final String additionalField3Key = "additionalField3";
    private static final String additionalField4Key = "additionalField4";
    private static final String additionalField5Key = "additionalField5";
    private static final String additionalFieldValue = "111111";
    private static final String checksumKey = "checksum";
    private static final String txUrlKey = "txURL";
    private static final String requestMsgKey = "requestMsg";

    private final String messageType;
    private final String currencyCode;
    private final RestTemplate restTemplate;
    private final boolean active;
    private final String redirectUrl;
    private final String originalReturnUrlKey;
    private final String gatewayTransactionStatusUrl;
    private final String gatewayUrl;
    private final String citizenUrl;
    private final String txDateFormat;
    private final RequestInfo requestInfo;
    private final PgDetailRepository pgDetailRepository;
    private final String paygovMerchantId;
    private final String paygovMerchantSecretKey;
    private final String paygovMerchantUser;
    private final String paygovMerchantPwd;

    /**
     * Initialize by populating all required config parameters
     *
     * @param restTemplate rest template instance to be used to make REST calls
     * @param environment containing all required config parameters
     */
    public PayGovGateway(RestTemplate restTemplate, Environment environment, ObjectMapper objectMapper,
            PgDetailRepository pgDetailRepository) {
        this.restTemplate = restTemplate;
        this.pgDetailRepository = pgDetailRepository;
        active = Boolean.valueOf(environment.getRequiredProperty("paygov.active"));
        messageType = environment.getRequiredProperty("paygov.messagetype");
        currencyCode = environment.getRequiredProperty("paygov.currency");
        paygovMerchantId = environment.getRequiredProperty("paygov.merchant.id");
        paygovMerchantSecretKey = environment.getRequiredProperty("paygov.merchant.secret.key");
        paygovMerchantUser = environment.getRequiredProperty("paygov.merchant.user");
        paygovMerchantPwd = environment.getRequiredProperty("paygov.merchant.pwd");
        redirectUrl = environment.getRequiredProperty("paygov.redirect.url");
        originalReturnUrlKey = environment.getRequiredProperty("paygov.original.return.url.key");
        gatewayTransactionStatusUrl = environment.getRequiredProperty("paygov.gateway.status.url");
        citizenUrl = environment.getRequiredProperty("egov.default.citizen.url");
        gatewayUrl = environment.getRequiredProperty("paygov.gateway.url");
        txDateFormat = environment.getRequiredProperty("paygov.dateformat");
        User userInfo = User.builder()
                .uuid("PG_DETAIL_GET")
                .type("SYSTEM")
                .roles(Collections.emptyList()).id(0L).build();

        requestInfo = new RequestInfo("", "", 0L, "", "", "", "", "", "", null, userInfo);
    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {
        HashMap<String, String> queryMap = new HashMap<>();
        queryMap.put(messageTypeKey, messageType);
        queryMap.put(merchantIdKey, paygovMerchantId);
        queryMap.put(orderIdKey, transaction.getTxnId());
        queryMap.put(customerIdKey, transaction.getUser() != null ? transaction.getUser().getUuid() : "");
        queryMap.put(transactionAmountKey, String.valueOf(transaction.getTxnAmount()));
        queryMap.put(currencyCodeKey, currencyCode);
        LocalDateTime currentDateTime = LocalDateTime.now();
        DateTimeFormatter format = DateTimeFormatter.ofPattern(txDateFormat);
        queryMap.put(requestDateTimeKey, format.format(currentDateTime));
        String returnUrl = transaction.getCallbackUrl();

        queryMap.put(serviceIdKey, getModuleCode(transaction));
        log.info("returnUrl::::{}", getReturnUrl(returnUrl, redirectUrl));
        queryMap.put(successUrlKey, getReturnUrl(returnUrl, redirectUrl));
        queryMap.put(failUrlKey, getReturnUrl(returnUrl, redirectUrl));
        StringBuilder userDetail = new StringBuilder();
        if (transaction.getUser() != null && StringUtils.hasLength(transaction.getUser().getMobileNumber())) {
            userDetail.append(transaction.getUser().getMobileNumber());
        }
        if (userDetail.isEmpty()) {
            userDetail.append(additionalFieldValue);
        }
        queryMap.put(additionalField1Key, userDetail.toString());
        queryMap.put(additionalField2Key, additionalFieldValue);
        queryMap.put(additionalField3Key, additionalFieldValue);
        queryMap.put(additionalField4Key, transaction.getConsumerCode());
        queryMap.put(additionalField5Key, getModuleCode(transaction));

        ArrayList<String> fields = new ArrayList<>();
        fields.add(queryMap.get(messageTypeKey));
        fields.add(queryMap.get(merchantIdKey));
        fields.add(queryMap.get(serviceIdKey));
        fields.add(queryMap.get(orderIdKey));
        fields.add(queryMap.get(customerIdKey));
        fields.add(queryMap.get(transactionAmountKey));
        fields.add(queryMap.get(currencyCodeKey));
        fields.add(queryMap.get(requestDateTimeKey));
        fields.add(queryMap.get(successUrlKey));
        fields.add(queryMap.get(failUrlKey));
        fields.add(queryMap.get(additionalField1Key));
        fields.add(queryMap.get(additionalField2Key));
        fields.add(queryMap.get(additionalField3Key));
        fields.add(queryMap.get(additionalField4Key));
        fields.add(queryMap.get(additionalField5Key));

        String message = String.join(fieldSeparator, fields);
        queryMap.put(checksumKey, PayGovUtils.generateCRC32Checksum(message, paygovMerchantSecretKey));
        queryMap.put(txUrlKey, gatewayUrl);
        DateTimeFormatter redirectDateFormat = DateTimeFormatter.ofPattern(redirectRequestDateTimePattern);
        queryMap.put(requestDateTimeKey, redirectDateFormat.format(currentDateTime));
        log.info("requestDateTimeKey::{}", queryMap.get(requestDateTimeKey));

        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        queryMap.forEach(params::add);
        UriComponents uriComponents = UriComponentsBuilder.fromHttpUrl(gatewayUrl).queryParams(params)
                .build();

        return uriComponents.toUri();
    }

    private String getModuleCode(Transaction transaction) {
        String moduleCode = transaction.getModule();
        if (StringUtils.hasLength(moduleCode)) {
            if (moduleCode.startsWith("PT"))
            {
                moduleCode = "PT001";
            }
            else if (moduleCode.startsWith("SW"))
            {
                moduleCode = "SW001";
            }
            else if (moduleCode.startsWith("WS"))
            {
                moduleCode = "WS001";
            }
            else if (moduleCode.startsWith("FSM"))
            {
                moduleCode = "FSM001";
            }
            else if (moduleCode.startsWith("TL"))
            {
                moduleCode = "TL001";
            }
            else if (moduleCode.startsWith("BPA"))
            {
                moduleCode = "BPA001";
            }            
            else
            {
                moduleCode = "MCS001";
            } 		
        }
        else
        {
            moduleCode = "MCS001";
        } 	
	log.info("Module::::"+moduleCode);    
        return moduleCode;
    }

    @Override
    public String generateRedirectFormData(Transaction transaction) {
        String urlData;
        HashMap<String, String> queryMap = new HashMap<>();
        queryMap.put(messageTypeKey, messageType);
        queryMap.put(merchantIdKey, paygovMerchantId);
        queryMap.put(serviceIdKey, getModuleCode(transaction));
        queryMap.put(orderIdKey, transaction.getTxnId());
        queryMap.put(customerIdKey, transaction.getUser() != null ? transaction.getUser().getUuid() : "");
        queryMap.put(transactionAmountKey, String.valueOf(transaction.getTxnAmount()));
        queryMap.put(currencyCodeKey, currencyCode);
        DateTimeFormatter format = DateTimeFormatter.ofPattern(txDateFormat);
        queryMap.put(requestDateTimeKey, format.format(LocalDateTime.now()));
        String returnUrl = transaction.getCallbackUrl().replace(citizenUrl, "");

        String domainName = returnUrl.replaceAll("http(s)?://|www\\.|/.*", "");
        String citizenReturnURL = returnUrl.split(domainName)[1];
        String moduleCode = "------";
        if (StringUtils.hasLength(transaction.getModule())) {
            if(transaction.getModule().length() < 6) {
                moduleCode= transaction.getModule() + moduleCode.substring(transaction.getModule().length()-1);
            }else {
                moduleCode =transaction.getModule();
            }
        }


        log.info("returnUrl::::"+getReturnUrl(citizenReturnURL, redirectUrl));
        queryMap.put(successUrlKey, getReturnUrl(citizenReturnURL, redirectUrl));
        queryMap.put(failUrlKey, getReturnUrl(citizenReturnURL, redirectUrl));
        StringBuilder userDetail = new StringBuilder();
        if (transaction.getUser() != null && StringUtils.hasLength(transaction.getUser().getMobileNumber())) {
            userDetail.append(transaction.getUser().getMobileNumber());
        }
        if (userDetail.isEmpty()) {
            userDetail.append(additionalFieldValue);
        }
        queryMap.put(additionalField1Key, userDetail.toString());
        queryMap.put(additionalField2Key, additionalFieldValue);
        queryMap.put(additionalField3Key, additionalFieldValue);
        queryMap.put(additionalField4Key, transaction.getConsumerCode());
        queryMap.put(additionalField5Key, moduleCode);



        ArrayList<String> fields = new ArrayList<>();
        fields.add(queryMap.get(messageTypeKey));
        fields.add(queryMap.get(merchantIdKey));
        fields.add(queryMap.get(serviceIdKey));
        fields.add(queryMap.get(orderIdKey));
        fields.add(queryMap.get(customerIdKey));
        fields.add(queryMap.get(transactionAmountKey));
        fields.add(queryMap.get(currencyCodeKey));
        fields.add(queryMap.get(requestDateTimeKey));
        fields.add(queryMap.get(successUrlKey));
        fields.add(queryMap.get(failUrlKey));
        fields.add(queryMap.get(additionalField1Key));
        fields.add(queryMap.get(additionalField2Key));
        fields.add(queryMap.get(additionalField3Key));
        fields.add(queryMap.get(additionalField4Key));
        fields.add(queryMap.get(additionalField5Key));

        String message = String.join(fieldSeparator, fields);
        queryMap.put(checksumKey, PayGovUtils.generateCRC32Checksum(message, paygovMerchantSecretKey));
        queryMap.put(txUrlKey, gatewayUrl);
        ObjectMapper mapper = new ObjectMapper();
        try {
            urlData= mapper.writeValueAsString(queryMap);
        } catch (Exception e) {
            log.error("PAYGOV URL generation failed", e);
            throw new CustomException("URL_GEN_FAILED",
                    "PAYGOV URL generation failed, gateway redirect URI cannot be generated");
        }
        return urlData;
    }



    private String getReturnUrl(String callbackUrl, String baseurl) {
        return UriComponentsBuilder.fromHttpUrl(baseurl).queryParam(originalReturnUrlKey, callbackUrl).build().toUriString();
    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> param) {
        log.debug("{}{}", txInputLogPrefix, currentStatus);
        try {
            // create auth credentials
            String authStr = paygovMerchantUser + ":" + paygovMerchantPwd;
            String base64Creds = Base64.getEncoder().encodeToString(authStr.getBytes());

            // create headers
            HttpHeaders headers = new HttpHeaders();
            headers.add("Authorization", "Basic " + base64Creds);

            // create request
            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            String requestmsg =fieldSeparator+ paygovMerchantId +fieldSeparator+currentStatus.getTxnId();
            params.add(requestMsgKey, requestmsg);
            HttpEntity<MultiValueMap<String, String>> entity = new HttpEntity<>(params, headers);
            log.debug("Calling PayGov status API for txnId={}", currentStatus.getTxnId());
            log.debug("requestmsg : "+ requestmsg);
            // make a request
            ResponseEntity<String> response = restTemplate.exchange(gatewayTransactionStatusUrl, HttpMethod.POST, entity, String.class);
            HttpStatusCode statusCode = response.getStatusCode();
            if(statusCode.equals(HttpStatus.OK)) {
                Transaction resp = transformRawResponse(response.getBody(), currentStatus, paygovMerchantSecretKey);
                log.debug("RESPONSE ON SUCCESS "+resp);
                return resp;
            }else {
                log.error("{}{}", txInputLogPrefix, currentStatus);
                log.error("NOT A SUCCESSFUL TX {}", response);
                throw new CustomException(unableToFetchStatus, unableToFetchStatusFromPayGovGateway);
            }
        }catch (HttpStatusCodeException ex) {
            log.error("{}{}", txInputLogPrefix, currentStatus);
            log.error("Error code "+ex.getStatusCode());
            log.error("Error getResponseBodyAsString code "+ex.getResponseBodyAsString());
            try {
                PayGovGatewayStatusResponse errorResponse = new ObjectMapper().readValue(ex.getResponseBodyAsString(),PayGovGatewayStatusResponse.class);
                //Error 404 --> No Data Found for given Request and 408 --> Session Time Out Error if not transaction has been initiated for 15 min
                if(errorResponse.getErrorCode().equals("404")||errorResponse.getErrorCode().equals("408")) {
                    return Transaction.builder().txnId(currentStatus.getTxnId())
                            .txnStatus(Transaction.TxnStatusEnum.FAILURE)
                            .txnStatusMsg(PgConstants.TXN_FAILURE_GATEWAY)
                            .gatewayStatusCode(errorResponse.getErrorCode()).gatewayStatusMsg(errorResponse.getErrorMessage())
                            .responseJson(ex.getResponseBodyAsString()).build();
                }
            } catch (Exception e) {
                log.error("Error in response transform",e);
            }

            log.error("Unable to fetch status from PayGov gateway ", ex);
            throw new CustomException(unableToFetchStatus, unableToFetchStatusFromPayGovGateway);
        } catch (RestClientException e) {
            log.error("Unable to fetch status from PayGov gateway ", e);
            throw new CustomException(unableToFetchStatus, unableToFetchStatusFromPayGovGateway);
        } catch (Exception e) {
            log.error("PayGov Checksum validation failed ", e);
            throw new CustomException("CHECKSUM_GEN_FAILED","Checksum generation failed, gateway redirect URI cannot be generated");
        }
    }

    @Override
    public boolean isActive() {
        return active;
    }

    @Override
    public String gatewayName() {
        return gatewayName;
    }

    @Override
    public String transactionIdKeyInResponse() {
        return "vpc_MerchTxnRef";
    }



    /**
     * Transform the Response string into PayGovGatewayStatusResponse object and return the transaction detail
     */
    private Transaction transformRawResponse(String resp, Transaction currentStatus, String secretKey)
            throws IOException {
        log.debug("Response Data "+resp);
        if (resp!=null) {

            //Validate the response against the checksum
            PayGovUtils.validateTransaction(resp, secretKey);

            String[] splitArray = resp.split("[|]");
            Transaction txStatus=null;
            PayGovGatewayStatusResponse statusResponse = new PayGovGatewayStatusResponse(splitArray[0]);
            int index =0;
            switch (statusResponse.getTxFlag()) {
                case "S":
    			/*For Success :
    			SuccessFlag|MessageType|SurePayMerchantId|ServiceId|OrderId|CustomerId|TransactionAmount|
    			CurrencyCode|PaymentMode|ResponseDateTime|SurePayTxnId|
    			BankTransactionNo|TransactionStatus|AdditionalInfo1|AdditionalInfo2|AdditionalInfo3|
    			AdditionalInfo4|AdditionalInfo5|ErrorCode|ErrorDescription|CheckSum*/
                    /*
                     * Sample Response :
                     * S|0100|UATSCBSG0000000207|SecuChhawani|PB_PG_2020_07_20_000153_16|
                     * 9eb6f880-c22f-4c1e-8f99-106bb3e0e60a|600.00|INR|UPI|20-07-2020|13557|pay_FGkHC8M8edSAmW|A|111111|111111|111111|111111|111111|||
                     */

                    statusResponse.setMessageType(splitArray[++index]);
                    statusResponse.setSurePayMerchantId(splitArray[++index]);
                    statusResponse.setServiceId(splitArray[++index]);
                    statusResponse.setOrderId(splitArray[++index]);
                    statusResponse.setCustomerId(splitArray[++index]);
                    statusResponse.setTransactionAmount(splitArray[++index]);
                    statusResponse.setCurrencyCode(splitArray[++index]);
                    statusResponse.setPaymentMode(splitArray[++index]);
                    statusResponse.setResponseDateTime(splitArray[++index]);
                    statusResponse.setSurePayTxnId(splitArray[++index]);
                    statusResponse.setBankTransactionNo(splitArray[++index]);
                    statusResponse.setTransactionStatus(splitArray[++index]);
                    statusResponse.setAdditionalInfo1(splitArray[++index]);
                    statusResponse.setAdditionalInfo2(splitArray[++index]);
                    statusResponse.setAdditionalInfo3(splitArray[++index]);
                    statusResponse.setAdditionalInfo4(splitArray[++index]);
                    statusResponse.setAdditionalInfo5(splitArray[++index]);
                    statusResponse.setErrorCode(splitArray[++index]);
                    statusResponse.setErrorDescription(splitArray[++index]);
                    statusResponse.setCheckSum(splitArray[++index]);
                    //Build tx Response object
                    txStatus = Transaction.builder().txnId(currentStatus.getTxnId())
                            .txnAmount(Utils.formatAmtAsRupee(statusResponse.getTransactionAmount()))
                            .txnStatus(Transaction.TxnStatusEnum.SUCCESS)
                            .txnStatusMsg(PgConstants.TXN_SUCCESS)
                            .gatewayTxnId(statusResponse.getSurePayTxnId())
                            .bankTransactionNo(statusResponse.getBankTransactionNo())
                            .gatewayPaymentMode(statusResponse.getPaymentMode())
                            .gatewayStatusCode(statusResponse.getTransactionStatus()).gatewayStatusMsg(statusResponse.getTransactionStatus())
                            .responseJson(resp).build();

                    break;
                case "F":
    			/*
    			 * FailureFlag|SurePayMerchantId|OrderId|ServiceId|PaymentMode|BankTransactionNo|
    			 ErrorCode|ErrorMessage|ErrorDescription|ResponseDateTime|CheckSum

    			 F|UATSCBSG0000000207|PB_PG_2020_07_22_000183_35|SecuChhawani|Wallet|
    			 pay_FHWjr1cdBNUt7y|400|PAYMENT_DECLINED_A|Payment failed|2020-07-22 17:06:06.366|1326393779
    			 */
                    statusResponse.setSurePayMerchantId(splitArray[++index]);
                    statusResponse.setOrderId(splitArray[++index]);
                    statusResponse.setServiceId(splitArray[++index]);
                    statusResponse.setPaymentMode(splitArray[++index]);
                    statusResponse.setBankTransactionNo(splitArray[++index]);
                    statusResponse.setErrorCode(splitArray[++index]);
                    statusResponse.setErrorMessage(splitArray[++index]);
                    statusResponse.setErrorDescription(splitArray[++index]);
                    statusResponse.setResponseDateTime(splitArray[++index]);
                    statusResponse.setCheckSum(splitArray[++index]);
                    statusResponse.setTransactionAmount(currentStatus.getTxnAmount());
                    String txStatusMsg =PgConstants.TXN_FAILURE_GATEWAY;
                    if(statusResponse.getErrorMessage().equalsIgnoreCase("PAYMENT_DECLINED_A")) {
                        txStatusMsg="Transaction Failed At Aggregator";
                    }else if(statusResponse.getErrorMessage().equalsIgnoreCase("PAYMENT_DECLINED_M")) {
                        txStatusMsg="Transaction Failed At Merchant ";
                    }else if(statusResponse.getErrorMessage().equalsIgnoreCase("PAYMENT_DECLINED_S")) {
                        txStatusMsg="Transaction Failed At Surepay";
                    }

                    //Build tx Response object
                    txStatus = Transaction.builder().txnId(currentStatus.getTxnId())
                            .txnStatus(Transaction.TxnStatusEnum.FAILURE)
                            .txnStatusMsg(txStatusMsg)
                            .gatewayTxnId(statusResponse.getSurePayTxnId())
                            .gatewayPaymentMode(statusResponse.getPaymentMode())
                            .bankTransactionNo(statusResponse.getBankTransactionNo())
                            .gatewayStatusCode(statusResponse.getErrorCode()).gatewayStatusMsg(statusResponse.getErrorMessage())
                            .responseJson(resp).build();
                    break;

                case "D":
                    index =0;
    			/*For Failure :
    			 FailureFlag|SurePayMerchantId|OrderId|ServiceId|PaymentMode|BankTransactionNo|
    			 ErrorCode|ErrorMessage|ErrorDescription|ResponseDateTime|CheckSum

    			 D|UATCBLSG0000000205|PB_PG_2020_07_22_000167_61|
    			 LuckChhawani||PAYMENT_DECLINED_M|2020-07-22 09:55:56.236|1250432021

    			 */
                    statusResponse.setSurePayMerchantId(splitArray[++index]);
                    statusResponse.setOrderId(splitArray[++index]);
                    statusResponse.setServiceId(splitArray[++index]);
                    statusResponse.setPaymentMode(splitArray[++index]);
                    statusResponse.setErrorMessage(splitArray[++index]);
                    statusResponse.setResponseDateTime(splitArray[++index]);
                    statusResponse.setCheckSum(splitArray[++index]);
                    //Build tx Response object
                    String txStatusMsgDecline =PgConstants.TXN_FAILURE_GATEWAY;
                    if(statusResponse.getErrorMessage().equalsIgnoreCase("PAYMENT_DECLINED_A")) {
                        txStatusMsgDecline="Transaction Failed At Aggregator";
                    }else if(statusResponse.getErrorMessage().equalsIgnoreCase("PAYMENT_DECLINED_M")) {
                        txStatusMsgDecline="Transaction Failed At Merchant ";
                    }else if(statusResponse.getErrorMessage().equalsIgnoreCase("PAYMENT_DECLINED_S")) {
                        txStatusMsgDecline="Transaction Failed At Surepay";
                    }
                    txStatus = Transaction.builder().txnId(currentStatus.getTxnId())
                            .txnStatus(Transaction.TxnStatusEnum.FAILURE)
                            .txnStatusMsg(txStatusMsgDecline)
                            .gatewayTxnId(statusResponse.getSurePayTxnId())
                            .gatewayPaymentMode(statusResponse.getPaymentMode())
                            .bankTransactionNo(statusResponse.getBankTransactionNo())
                            .gatewayStatusCode(statusResponse.getTxFlag()).gatewayStatusMsg(statusResponse.getErrorMessage())
                            .responseJson(resp).build();
                    break;
                case "I":
    			/* For Initiated :
    			 InitiatedFlag|SurePayMerchantId|OrderId|ServiceId|PaymentMode|ErrorDescription|
    			 ResponseDateTime|CheckSum

    			 I|UATSCBSG0000000207|PB_PG_2020_07_22_000168_45|SecuChhawani||
    			 ORDER_INITIATED|2020-07-22 10:27:28.312|481313839
    			 */
                    statusResponse.setSurePayMerchantId(splitArray[++index]);
                    statusResponse.setOrderId(splitArray[++index]);
                    statusResponse.setServiceId(splitArray[++index]);
                    statusResponse.setPaymentMode(splitArray[++index]);
                    statusResponse.setErrorDescription(splitArray[++index]);
                    statusResponse.setResponseDateTime(splitArray[++index]);
                    statusResponse.setCheckSum(splitArray[++index]);
                    //Build tx Response object
                    txStatus = Transaction.builder().txnId(currentStatus.getTxnId())
                            .txnStatus(Transaction.TxnStatusEnum.PENDING)
                            .gatewayPaymentMode(statusResponse.getPaymentMode())
                            .gatewayStatusCode(statusResponse.getTxFlag())
                            .gatewayStatusMsg(statusResponse.getErrorDescription())
                            .responseJson(resp).build();
                    break;
                default :
                    throw new CustomException(unableToFetchStatus, "Unable to fetch Status of transaction");
            }
            log.info("Encoded value "+resp);
            log.info("PayGovGatewayStatusResponse --> "+statusResponse);
            log.info("Transaction --> "+txStatus);
            return txStatus;
        } else {
            log.error("Received error response from status call : " + resp);
            throw new CustomException(unableToFetchStatus, unableToFetchStatusFromPayGovGateway);
        }
    }

	@Override
	public Refund initiateRefund(Refund refundTxn) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Refund fetchRefundStatus(Refund refundRequest) {
		// TODO Auto-generated method stub
		return null;
	}

}