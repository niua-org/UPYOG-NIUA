package org.egov.pg.service.gateways.nttdata;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import org.egov.pg.models.Refund;
import org.egov.pg.config.NttdataPropertyKeys;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.EnrichmentService;
import org.egov.pg.service.Gateway;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class NttdataGateway implements Gateway {

    private static final String GATEWAY_NAME = "NTTDATA";
    private static final String STATUS_OTS0000 = "OTS0000";
    private static final String STATUS_OTS0551 = "OTS0551";
    private static final String PREFIX_ENC_DATA = "encData";
    private static final String PREFIX_MERCH_ID = "merchId";
    private static final String SPLIT_AMP_MERCH_ID = "\\&merchId=";
    private static final String ENC_DATA_EQUALS = "encData=";
    private static final String MSG_STATUS_API_ERROR = "Some Error Occured in Status API Call";
    private static final String LOG_DECRYPTED_DATA = "DecryptedData------: ";
    private static final String LOG_SERVER_RESP = "serverResp Result------: ";
    private static final String MSG_SOMETHING_WENT_WRONG = "Something Went Wrong!";
    private static final String LOG_SERR_RESP_PREFIX = "serrResp---: ";
    private static final String JSON_PARAM_ATOM_TOKEN_ID = "atomTokenId";

    private final String merchantHost;
    private final String merchantPathAtom;
    private final String merchantPathStatus;
    private final String merchantId;
    private final boolean active;
    private ObjectMapper objectMapper;

    private final String originalReturnUrlKey;
    private final String redirectUrl;
    private final String refundApi;
    private final String refundStatusApi;
    private final String merchantApiCredential;
    private final String refundSignatureHashKey;
    private final String authDecryptKey;
    private final String authEncryptKey;
    private final EnrichmentService enrichmentService;

    @Autowired
    public NttdataGateway(ObjectMapper objectMapper, Environment environment, EnrichmentService enrichmentService) {
        this.objectMapper = objectMapper;
        this.enrichmentService = enrichmentService;

        this.active = Boolean.valueOf(environment.getRequiredProperty("nttdata.active"));
        this.merchantId = environment.getRequiredProperty("nttdata.merchant.id");
        this.merchantHost = environment.getRequiredProperty("nttdata.merchant.checkout.host");
        this.merchantPathAtom = environment.getRequiredProperty("nttdata.gateway.url.atom");
        this.merchantPathStatus = environment.getRequiredProperty("nttdata.gateway.url.status");
        this.redirectUrl = environment.getRequiredProperty("nttdata.redirect.url");
        this.originalReturnUrlKey = environment.getRequiredProperty("nttdata.original.return.url.key");
        this.refundApi = environment.getRequiredProperty("nttdata.refund.url");
        this.refundStatusApi = environment.getRequiredProperty("nttdata.refund.url.status");
        this.merchantApiCredential = environment.getRequiredProperty(NttdataPropertyKeys.MERCHANT_API_CREDENTIAL);
        this.refundSignatureHashKey = environment.getRequiredProperty(NttdataPropertyKeys.REFUND_SIGNATURE_HASH_KEY);
        this.authDecryptKey = environment.getRequiredProperty(NttdataPropertyKeys.AUTH_DECRYPT_KEY);
        this.authEncryptKey = environment.getRequiredProperty(NttdataPropertyKeys.AUTH_ENCRYPT_KEY);
    }

    public ResponseParser decryptData(String encData)
    {
		String decData=AuthEncryption.getAuthDecrypted(encData, authDecryptKey);

		try {
			return objectMapper.readValue(decData, ResponseParser.class);
		} catch (JsonProcessingException e) {
			log.error("Failed to parse decrypted NTT Data response", e);
		}
		return null;

    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {
        log.debug("############################ NTT DATA AUTH Controller Post #########################");
        String authJson = buildAuthRequestJson(transaction);
        try {
            String atomTokenId = fetchAtomTokenId(authJson);
            return buildCheckoutRedirectUri(transaction, atomTokenId);
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("NTT Data fetch Token failed", e);
            throw new CustomException("CHECKSUM_GEN_FAILED", " gateway redirect URI cannot be generated");
        }
    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        String statusJson = buildStatusVerificationJson(currentStatus);
        try {
            ResponseParser resp = fetchTransactionStatusResponse(statusJson);
            return transformRawResponse(resp, currentStatus);
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("NTT Data fetch status failed", e);
            throw new CustomException("CHECKSUM_GEN_FAILED", "Gateway Status API error!!!");
        }
    }

    private String buildAuthRequestJson(Transaction transaction) {
        String merchantTxnId = transaction.getTxnId();
        log.debug("MerchantId------: " + merchantId);
        log.debug("Amount----------: " + transaction.getTxnAmount());
        log.debug("MerchantTxnId---: " + merchantTxnId);

        MerchDetails merchDetails = new MerchDetails();
        merchDetails.setMerchId(merchantId);
        merchDetails.setMerchTxnId(merchantTxnId);
        merchDetails.setUserId("");
        merchDetails.setMerchantApiCredential(merchantApiCredential);
        DateTimeFormatter myFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        String dateFormat = myFormat.format(LocalDateTime.now(ZoneId.systemDefault()));
        merchDetails.setMerchTxnDate(dateFormat);

        PayDetails payDetails = new PayDetails();
        payDetails.setAmount(transaction.getTxnAmount());
        payDetails.setCustAccNo(transaction.getConsumerCode());
        payDetails.setTxnCurrency("INR");
        payDetails.setProduct("NSE");

        CustDetails custDetails = new CustDetails();
        custDetails.setCustEmail(transaction.getUser().getEmailId());
        custDetails.setCustMobile(transaction.getUser().getMobileNumber());

        HeadDetails headDetails = new HeadDetails();
        headDetails.setApi("AUTH");
        headDetails.setVersion("OTSv1.1");
        headDetails.setPlatform("FLASH");

        Extras extras = new Extras();
        extras.setUdf1("");
        extras.setUdf2("");
        extras.setUdf3("");
        extras.setUdf4("");
        extras.setUdf5("");

        PayInstrument payInstrument = new PayInstrument();
        payInstrument.setMerchDetails(merchDetails);
        payInstrument.setPayDetails(payDetails);
        payInstrument.setCustDetails(custDetails);
        payInstrument.setHeadDetails(headDetails);
        payInstrument.setExtras(extras);

        OtsTransaction otsTxn = new OtsTransaction();
        otsTxn.setPayInstrument(payInstrument);

        String json = new Gson().toJson(otsTxn);
        log.debug("Final JsonOutput----: " + json);
        return json;
    }

    private String fetchAtomTokenId(String json) {
        try {
            String encryptedData = AuthEncryption.getAuthEncrypted(json, authEncryptKey);
            log.debug("EncryptedData------: " + encryptedData);

            String serverResp = AipayService.getAtomTokenId(merchantId, encryptedData, merchantPathAtom);
            log.debug(LOG_SERVER_RESP + serverResp);
            if (serverResp != null) {
                log.debug("serverResp Length------: " + serverResp.length());
                log.debug("serverResp Condition---: " + serverResp.startsWith(PREFIX_MERCH_ID));
            }

            if (serverResp == null || !serverResp.startsWith(PREFIX_MERCH_ID)) {
                log.debug(MSG_SOMETHING_WENT_WRONG);
                throw new CustomException(null, "Auth API response is not Valid!! ");
            }

            String decryptResponse = serverResp.split("\\&encData=")[1];
            log.debug(LOG_SERR_RESP_PREFIX + decryptResponse);

            String decryptedData = AuthEncryption.getAuthDecrypted(decryptResponse, authDecryptKey);
            log.debug(LOG_DECRYPTED_DATA + decryptedData);

            ServerResponse serverResponse = new Gson().fromJson(decryptedData, ServerResponse.class);
            String atomTokenId = serverResponse.getAtomTokenId();
            log.debug("serverResponse-----: " + serverResponse);
            log.debug("TokenId------------: " + atomTokenId);
            return atomTokenId;
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.error("Some Error Occured in token API Call", e);
            throw new CustomException(null, "Some Error Occured in token API Call");
        }
    }

    private URI buildCheckoutRedirectUri(Transaction transaction, String atomTokenId) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add(JSON_PARAM_ATOM_TOKEN_ID, atomTokenId);
        params.add(PREFIX_MERCH_ID, merchantId);
        params.add("custEmail", transaction.getUser().getEmailId());
        params.add("custMobile", transaction.getUser().getMobileNumber());
        params.add("returnURL", getReturnUrl(transaction.getCallbackUrl(), redirectUrl));
        return UriComponentsBuilder.fromHttpUrl(merchantHost).queryParams(params).build().toUri();
    }

    private String buildStatusVerificationJson(Transaction currentStatus) {
        String merchantTxnId = currentStatus.getTxnId();
        log.debug("MerchantId------: " + merchantId);
        log.debug("Amount----------: " + currentStatus.getTxnAmount());
        log.debug("MerchantTxnId---: " + merchantTxnId);

        MerchDetails merchDetails = new MerchDetails();
        merchDetails.setMerchId(merchantId);
        merchDetails.setMerchTxnId(merchantTxnId);
        merchDetails.setMerchantApiCredential(merchantApiCredential);
        DateTimeFormatter myFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        String dateFormat = myFormat.format(LocalDateTime.now(ZoneId.systemDefault()));
        merchDetails.setMerchTxnDate(dateFormat);

        PayDetails payDetails = new PayDetails();
        payDetails.setAmount(currentStatus.getTxnAmount());
        payDetails.setTxnCurrency("INR");
        String signature = merchantId + merchantApiCredential + merchantTxnId + currentStatus.getTxnAmount() + "INR"
                + "TXNVERIFICATION";
        payDetails.setSignature(AtomSignature.generateSignature(refundSignatureHashKey, signature));

        HeadDetails headDetails = new HeadDetails();
        headDetails.setApi("TXNVERIFICATION");
        headDetails.setSource("OTS");

        PayInstrument payInstrument = new PayInstrument();
        payInstrument.setMerchDetails(merchDetails);
        payInstrument.setPayDetails(payDetails);
        payInstrument.setHeadDetails(headDetails);

        OtsTransaction otsTxn = new OtsTransaction();
        otsTxn.setPayInstrument(payInstrument);

        String json = new Gson().toJson(otsTxn);
        log.debug("Final JsonOutput----: " + json);
        return json;
    }

    private ResponseParser fetchTransactionStatusResponse(String json) {
        try {
            String encryptedData = AuthEncryption.getAuthEncrypted(json, authEncryptKey);
            log.debug("EncryptedData------: " + encryptedData);

            String serverResp = AipayService.getTransactionStatus(merchantId, encryptedData, merchantPathStatus);
            log.debug(LOG_SERVER_RESP + serverResp);
            if (serverResp != null) {
                log.debug("serverResp Length------: " + serverResp.length());
                log.debug("serverResp Condition---: " + serverResp.startsWith(PREFIX_ENC_DATA));
            }

            if (serverResp == null || !serverResp.startsWith(PREFIX_ENC_DATA)) {
                log.debug(MSG_SOMETHING_WENT_WRONG);
                throw new CustomException(null, "Auth API response is not Valid!! ");
            }

            String decryptResponsePrefix = serverResp.split(SPLIT_AMP_MERCH_ID)[0];
            String decryptResponse = decryptResponsePrefix.split(ENC_DATA_EQUALS)[1];
            log.debug(LOG_SERR_RESP_PREFIX + decryptResponse);

            String decryptedData = AuthEncryption.getAuthDecrypted(decryptResponse, authDecryptKey);
            log.debug(LOG_DECRYPTED_DATA + decryptedData);
            if (!decryptedData.contains(STATUS_OTS0000)) {
                throw new CustomException(null, "Response from Fetch API is " + decryptedData);
            }
            return objectMapper.readValue(decryptedData, ResponseParser.class);
        } catch (CustomException e) {
            throw e;
        } catch (JsonProcessingException e) {
            log.error(MSG_STATUS_API_ERROR, e);
            throw new CustomException(null, MSG_STATUS_API_ERROR);
        } catch (Exception e) {
            log.error(MSG_STATUS_API_ERROR + e);
            throw new CustomException(null, MSG_STATUS_API_ERROR);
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
        return "transactionId";
    }

    private Transaction transformRawResponse(ResponseParser resp, Transaction currentStatus) {
        Transaction.TxnStatusEnum status;

        if(resp !=null && resp.getPayInstrument() !=null)
        {
        if (resp.getPayInstrument().get(0).getResponseDetails().getStatusCode().equals(STATUS_OTS0000)) {
            status = Transaction.TxnStatusEnum.SUCCESS;

            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnAmount(resp.getPayInstrument().get(0).getPayDetails().getTotalAmount())
                    .txnStatus(status)
                    .gatewayTxnId(resp.getPayInstrument().get(0).getPayModeSpecificData().getBankDetails().getBankTxnId())
                    .gatewayStatusCode(resp.getPayInstrument().get(0).getResponseDetails().getStatusCode())
                    .gatewayStatusMsg(resp.getPayInstrument().get(0).getResponseDetails().getMessage())
                    .responseJson(resp)
                    .build();
        } else {
            if (resp.getPayInstrument().get(0).getResponseDetails().getStatusCode().equalsIgnoreCase(STATUS_OTS0551))
                status = Transaction.TxnStatusEnum.PENDING;
            else
                status = Transaction.TxnStatusEnum.FAILURE;
            return Transaction.builder()
                    .txnId(currentStatus.getTxnId())
                    .txnStatus(status)
                    .gatewayTxnId(resp.getPayInstrument().get(0).getPayModeSpecificData().getBankDetails().getBankTxnId())
                    .gatewayStatusCode(resp.getPayInstrument().get(0).getResponseDetails().getStatusCode())
                    .gatewayStatusMsg(resp.getPayInstrument().get(0).getResponseDetails().getMessage())
                     .responseJson(resp)
                    .build();
        }
        }
        else
        {
        	log.error(MSG_STATUS_API_ERROR);
            throw new CustomException(null, "Some Error Occured in token API Call");
		}
        

    }
    private String getReturnUrl(String callbackUrl, String baseurl) {
        return UriComponentsBuilder.fromHttpUrl(baseurl).queryParam(originalReturnUrlKey, callbackUrl).build().toUriString();
    }

    @Override
    public String generateRedirectFormData(Transaction transaction) {
        return null;
    }

    
    @Override
	public Refund initiateRefund(Refund refundRequest) {
		try {
			Gson gson = new Gson();
			String merchantId = this.merchantId;
			RefundTransaction refundTxn = enrichmentService.enrichRefundTransaction(refundRequest,merchantId);
			String refundJson = gson.toJson(refundTxn);
			log.info("Request json : {}",refundTxn);
			log.debug("Request json string:" + refundJson);
			log.debug("Request json :" + refundTxn.toString());
			String encryptedData = "";
			String decryptedData = "";
			String decryptResponsee = "";
			String serverResp = "";
			encryptedData = AuthEncryption.getAuthEncrypted(refundJson, authEncryptKey);
			serverResp = AipayService.processRefund(merchantId, encryptedData, refundApi);
			if ((serverResp != null) && (serverResp.startsWith(PREFIX_ENC_DATA))) {
				decryptResponsee = serverResp.split(SPLIT_AMP_MERCH_ID)[0];
				String decryptResponse = decryptResponsee.split(ENC_DATA_EQUALS)[1];

				log.debug(LOG_SERR_RESP_PREFIX + decryptResponse);

				decryptedData = AuthEncryption.getAuthDecrypted(decryptResponse, authDecryptKey);
				log.debug(LOG_DECRYPTED_DATA + decryptedData);
				RefundResponseParser resp = objectMapper.readValue(decryptedData, RefundResponseParser.class);
				return transformRawRefundResponse(resp, refundRequest);

			} else {
				log.debug(MSG_SOMETHING_WENT_WRONG);
				throw new CustomException(null, "Auth API response is not Valid!! ");

			}

		} catch (Exception e) {
			log.error("Refund failed", e);
			throw new CustomException("REFUND_ERROR", "Refund initiation failed");
		}
	}
	
	private Refund transformRawRefundResponse(RefundResponseParser resp, Refund refundRequest) {
		Refund.RefundStatusEnum status;

		if (resp != null && resp.getRefundPayInstrument() != null) {
			if (resp.getRefundPayInstrument().getResponseDetails().getStatusCode().equals(STATUS_OTS0000)
					|| resp.getRefundPayInstrument().getResponseDetails().getStatusCode().equals("OTS0001")) {
				status = Refund.RefundStatusEnum.SUCCESS;

				return Refund.builder().refundId(refundRequest.getRefundId()).status(status)
						.refundAmount(BigDecimal.valueOf(resp.getRefundPayInstrument().getPayDetails().getTotalRefundAmount()))
						.originalTxnId(refundRequest.getOriginalTxnId())
						.gatewayStatusCode(resp.getRefundPayInstrument().getResponseDetails().getStatusCode())
						.atomTxnId(resp.getRefundPayInstrument().getPayDetails().getAtomTxnId())
						.gatewayStatusMsg(resp.getRefundPayInstrument().getResponseDetails().getDescription())
						.build();
			} else {
				if (resp.getRefundPayInstrument().getResponseDetails().getStatusCode().equals(STATUS_OTS0551)) {
					status = Refund.RefundStatusEnum.PENDING;
				} else {
					status = Refund.RefundStatusEnum.FAILURE;
				}
				
				PayDetails payDetails = resp.getRefundPayInstrument().getPayDetails();

				BigDecimal refundAmount = payDetails != null
				        && payDetails.getTotalRefundAmount() != null
				        ? BigDecimal.valueOf(payDetails.getTotalRefundAmount())
				        : refundRequest.getRefundAmount();
				
				return Refund.builder().refundId(refundRequest.getRefundId()).status(status)
						.refundAmount(refundAmount)
						.originalTxnId(refundRequest.getOriginalTxnId())
						.gatewayStatusCode(resp.getRefundPayInstrument().getResponseDetails().getStatusCode())
						.gatewayStatusMsg(resp.getRefundPayInstrument().getResponseDetails().getDescription())
						.build();
			}
		} else {
			log.error(MSG_STATUS_API_ERROR);
			throw new CustomException(null, "Response from Gateway is NULL");
		}
	}
	
	@Override
	public Refund fetchRefundStatus(Refund refundRequest) {

		try {
			Gson gson = new Gson();

			String merchantId = this.merchantId;
			RefundTransaction refundTxn = enrichmentService.enrichRefundStatusTransaction(refundRequest, merchantId);

			String statusRequestJson = gson.toJson(refundTxn);
			log.info("Refund Status Request JSON: {}", statusRequestJson);

			String encryptedData = AuthEncryption.getAuthEncrypted(statusRequestJson,
					authEncryptKey);

			String serverResp = AipayService.getTransactionStatus(merchantId, encryptedData, refundStatusApi);

			if (serverResp == null || !serverResp.startsWith(PREFIX_ENC_DATA)) {
				throw new CustomException(null, "Invalid response from Refund Status API");
			}

			String encData = serverResp.split(SPLIT_AMP_MERCH_ID)[0].replace(ENC_DATA_EQUALS, "");

			String decryptedData = AuthEncryption.getAuthDecrypted(encData, authDecryptKey);

			log.info("Refund Status Decrypted Response: {}", decryptedData);

			RefundResponseParser response = objectMapper.readValue(decryptedData, RefundResponseParser.class);

			return transformRefundStatusResponse(response, refundRequest);

		} catch (Exception e) {
			log.error("Refund status fetch failed", e);
			throw new CustomException("REFUND_STATUS_ERROR", "Failed to fetch refund status");
		}
	}


	private Refund transformRefundStatusResponse(RefundResponseParser resp, Refund currentRefund) {

	    if (resp == null || resp.getRefundPayInstrument() == null) {
	        log.error("Null response received from Refund Status API");
	        throw new CustomException(null, "Invalid response from Refund Status API");
	    }

	    Refund.RefundStatusEnum status;
	    String statusCode = resp.getRefundPayInstrument().getResponseDetails().getStatusCode();
	    String statusMsg = resp.getRefundPayInstrument().getResponseDetails().getMessage();

	    if (STATUS_OTS0000.equalsIgnoreCase(statusCode)) {
	        status = Refund.RefundStatusEnum.SUCCESS;

	    } else if (STATUS_OTS0551.equalsIgnoreCase(statusCode)) {

	        status = Refund.RefundStatusEnum.PENDING;

	    } else {
	        status = Refund.RefundStatusEnum.FAILURE;
	    }

	   
	    String refundTxnId = null;
	    String refundAmt = null;

	    try {
	        if (resp.getRefundPayInstrument().getRefundStatusDetails() != null
	                && resp.getRefundPayInstrument().getRefundStatusDetails().getRefundDetails() != null
	                && !resp.getRefundPayInstrument().getRefundStatusDetails().getRefundDetails().isEmpty()) {

	            RefundDetails refundDetails =
	                    resp.getRefundPayInstrument().getRefundStatusDetails().getRefundDetails().get(0);

	            if (refundDetails.getRefundStatus() != null
	                    && !refundDetails.getRefundStatus().isEmpty()) {

	                RefundStatus refundStatus = refundDetails.getRefundStatus().get(0);

	                refundTxnId = String.valueOf(resp.getRefundPayInstrument().getPayDetails().getAtomTxnId());
	                refundAmt = refundStatus.getRefundAmt();
	            }
	        }
	    } catch (Exception e) {
	        log.warn("Unable to parse refundTxnId or refundAmt from refund status response", e);
	    }

	    return Refund.builder()
	            .id(currentRefund.getId())
	            .tenantId(currentRefund.getTenantId())
	            .refundId(currentRefund.getRefundId())
	            .originalTxnId(currentRefund.getOriginalTxnId())
	            .serviceCode(currentRefund.getServiceCode())
	            .originalAmount(currentRefund.getOriginalAmount())
	            .refundAmount(refundAmt != null ? new BigDecimal(refundAmt) : currentRefund.getRefundAmount())
	            .gateway(currentRefund.getGateway())
	            .consumerCode(currentRefund.getConsumerCode())
	            .gatewayTxnId(refundTxnId)
	            .gatewayStatusCode(statusCode)
	            .gatewayStatusMsg(statusMsg)
	            .status(status)
	            .auditDetails(currentRefund.getAuditDetails())
	            .build();
	}


	



}