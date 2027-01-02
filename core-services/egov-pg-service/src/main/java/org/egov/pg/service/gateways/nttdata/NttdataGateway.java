package org.egov.pg.service.gateways.nttdata;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.egov.pg.models.Refund;
import org.egov.pg.models.Transaction;
import org.egov.pg.service.EnrichmentService;
import org.egov.pg.service.Gateway;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class NttdataGateway implements Gateway {

    private static final String GATEWAY_NAME = "NTTDATA";
    private static final String AUTH_DECRYPT_KEY = "75AEF0FA1B94B3C10D4F5B268F757F11";
    private static final String AUTH_ENCRYPT_KEY = "A4476C2062FFA58980DC8F79EB6A799E";
    private static final String STATUS_OTS0000 = "OTS0000";
    private static final String STATUS_OTS0551 = "OTS0551";
    private static final String PREFIX_ENC_DATA = "encData";
    private static final String PREFIX_MERCH_ID = "merchId";
    private static final String SPLIT_AMP_MERCH_ID = "\\&merchId=";
    private static final String ENC_DATA_EQUALS = "encData=";
    private static final String MSG_STATUS_API_ERROR = "Some Error Occured in Status API Call";
    private static final String LOG_DECRYPTED_DATA = "DecryptedData------: ";
    private static final String LOG_SERVER_RESP = "serverResp Result------: ";

    private final String MERCHANT_HOST;
    private final String MERCHANT_PATH_ATOM;
    private final String MERCHANT_PATH_STATUS;
    private final String MERCHANT_ID;
    private final boolean ACTIVE;
    private ObjectMapper objectMapper;

    private final String ORIGINAL_RETURN_URL_KEY;
    private final String REDIRECT_URL;
    private final String REFUND_API;
    private final String REFUND_STATUS_API;
    private final String MERCHANT_API_CREDENTIAL;
    private final String refundSignatureHashKey;
    private final EnrichmentService enrichmentService;

    @Autowired
    public NttdataGateway(ObjectMapper objectMapper, Environment environment, EnrichmentService enrichmentService) {
        this.objectMapper = objectMapper;
        this.enrichmentService = enrichmentService;

        ACTIVE = Boolean.valueOf(environment.getRequiredProperty("nttdata.active"));
        MERCHANT_ID =  environment.getRequiredProperty("nttdata.merchant.id");
        MERCHANT_HOST = environment.getRequiredProperty("nttdata.merchant.checkout.host");
        MERCHANT_PATH_ATOM=environment.getRequiredProperty("nttdata.gateway.url.atom");
        MERCHANT_PATH_STATUS = environment.getRequiredProperty("nttdata.gateway.url.status");
        REDIRECT_URL = environment.getRequiredProperty("nttdata.redirect.url");
        ORIGINAL_RETURN_URL_KEY = environment.getRequiredProperty("nttdata.original.return.url.key");
        REFUND_API = environment.getRequiredProperty("nttdata.refund.url");
        REFUND_STATUS_API=environment.getRequiredProperty("nttdata.refund.url.status");
        MERCHANT_API_CREDENTIAL = environment.getRequiredProperty("nttdata.merchant.api.password");
        refundSignatureHashKey = environment.getRequiredProperty("nttdata.refund.signature.hash.key");
    }

    public ResponseParser decryptData(String encData)
    {
		String decData=AuthEncryption.getAuthDecrypted(encData, AUTH_DECRYPT_KEY);

		try {
			return objectMapper.readValue(decData, ResponseParser.class);
		} catch (JsonProcessingException e) {
			log.error("Failed to parse decrypted NTT Data response", e);
		}
		return null;

    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {
    	String encryptedData = "";
		String decryptedData = "";

		System.out.println("############################ NTT DATA AUTH Controller Post #########################");

		String merchantId = MERCHANT_ID;

		String merchantTxnId = transaction.getTxnId();


		System.out.println("MerchantId------: " + merchantId);
		System.out.println("Amount----------: " + transaction.getTxnAmount());
		System.out.println("MerchantTxnId---: " + merchantTxnId);

		MerchDetails merchDetails = new MerchDetails();
		merchDetails.setMerchId(merchantId);
		merchDetails.setMerchTxnId(merchantTxnId);
		merchDetails.setUserId("");
		merchDetails.setPassword(MERCHANT_API_CREDENTIAL);
		DateTimeFormatter myFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
		LocalDateTime date = LocalDateTime.now(ZoneId.systemDefault());
		String dateFormat = myFormat.format(date);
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

		Gson gson = new Gson();
		String json = gson.toJson(otsTxn);
		System.out.println("Final JsonOutput----: " + json);

		String serverResp = "";
		String decryptResponse = "";
		String atomTokenId="";
		try {
			encryptedData = AuthEncryption.getAuthEncrypted(json, AUTH_ENCRYPT_KEY);
			System.out.println("EncryptedData------: " + encryptedData);
			try {
			serverResp = AipayService.getAtomTokenId(merchantId, encryptedData,MERCHANT_PATH_ATOM);
			System.out.println(LOG_SERVER_RESP + serverResp);
			if (serverResp != null) {
				System.out.println("serverResp Length------: " + serverResp.length());
				System.out.println("serverResp Condition---: " + serverResp.startsWith(PREFIX_MERCH_ID));
			}

			if ((serverResp != null) && (serverResp.startsWith(PREFIX_MERCH_ID))) {
				decryptResponse = serverResp.split("\\&encData=")[1];
				System.out.println("serrResp---: " + decryptResponse);

				decryptedData = AuthEncryption.getAuthDecrypted(decryptResponse, AUTH_DECRYPT_KEY);
				System.out.println(LOG_DECRYPTED_DATA + decryptedData);

				ServerResponse serverResponse = new ServerResponse();
				serverResponse = (ServerResponse) gson.fromJson(decryptedData, ServerResponse.class);

				atomTokenId = serverResponse.getAtomTokenId();
				System.out.println("serverResponse-----: " + serverResponse);
				System.out.println("TokenId------------: " + atomTokenId);
				
			} else {
				System.out.println("Something Went Wrong!");
	            throw new CustomException(null, "Auth API response is not Valid!! ");

				
			}
		}
		catch (Exception e) {
            log.error("Some Error Occured in token API Call", e);
            throw new CustomException(null, "Some Error Occured in token API Call");
		}
			HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            params.add("atomTokenId", atomTokenId);
            params.add("merchId", merchantId);
            params.add("custEmail", transaction.getUser().getEmailId());
            params.add("custMobile", transaction.getUser().getMobileNumber());
            params.add("returnURL", getReturnUrl(transaction.getCallbackUrl(), REDIRECT_URL));
            UriComponents uriComponents = UriComponentsBuilder.fromHttpUrl(MERCHANT_HOST).queryParams(params)
                    .build();

            return uriComponents.toUri();
        } catch (Exception e) {
            log.error("NTT Data fetch Token failed", e);
            throw new CustomException("CHECKSUM_GEN_FAILED", " gateway redirect URI cannot be generated");
        }

    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        
		String merchantId = MERCHANT_ID;
		String merchantTxnId = currentStatus.getTxnId();
		System.out.println("MerchantId------: " + merchantId);
		System.out.println("Amount----------: " + currentStatus.getTxnAmount());
		System.out.println("MerchantTxnId---: " + merchantTxnId);

		MerchDetails merchDetails = new MerchDetails();
		merchDetails.setMerchId(merchantId);
		merchDetails.setMerchTxnId(merchantTxnId);
		merchDetails.setPassword(MERCHANT_API_CREDENTIAL);
		DateTimeFormatter myFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd");
		LocalDateTime date = LocalDateTime.now(ZoneId.systemDefault());
		String dateFormat = myFormat.format(date);
		merchDetails.setMerchTxnDate(dateFormat);
		PayDetails payDetails = new PayDetails();
		payDetails.setAmount(currentStatus.getTxnAmount());
		payDetails.setTxnCurrency("INR");
		String signature = merchantId + MERCHANT_API_CREDENTIAL + merchantTxnId + currentStatus.getTxnAmount() + "INR"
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

		Gson gson = new Gson();
		String json = gson.toJson(otsTxn);
		System.out.println("Final JsonOutput----: " + json);

		String encryptedData="",decryptedData="";
		String serverResp = "";
		String decryptResponsee = "";
		try {
		
			encryptedData = AuthEncryption.getAuthEncrypted(json, AUTH_ENCRYPT_KEY);
			System.out.println("EncryptedData------: " + encryptedData);
			try {
				serverResp = AipayService.getTransactionStatus(merchantId, encryptedData,MERCHANT_PATH_STATUS);
				System.out.println(LOG_SERVER_RESP + serverResp);
				if (serverResp != null) {
					System.out.println("serverResp Length------: " + serverResp.length());
					System.out.println("serverResp Condition---: " + serverResp.startsWith(PREFIX_ENC_DATA));
				}

				if ((serverResp != null) && (serverResp.startsWith(PREFIX_ENC_DATA))) {
					decryptResponsee = serverResp.split(SPLIT_AMP_MERCH_ID)[0];
					String decryptResponse = decryptResponsee.split(ENC_DATA_EQUALS)[1];

					System.out.println("serrResp---: " + decryptResponse);

					decryptedData = AuthEncryption.getAuthDecrypted(decryptResponse, AUTH_DECRYPT_KEY);
					System.out.println(LOG_DECRYPTED_DATA + decryptedData);
					if(!decryptedData.contains(STATUS_OTS0000))
						throw new CustomException(null, "Response from Fetch API is "+decryptedData);
					ResponseParser resp = objectMapper.readValue(decryptedData, ResponseParser.class);
		           return transformRawResponse(resp, currentStatus);
	
				} else {
					System.out.println("Something Went Wrong!");
		            throw new CustomException(null, "Auth API response is not Valid!! ");

					
				}
			}
			catch (Exception e) {
	            log.error(MSG_STATUS_API_ERROR + e);
	            throw new CustomException(null, MSG_STATUS_API_ERROR);
			}
		}
		catch (Exception e) {
            log.error("NTT Data fetch status failed", e);
            throw new CustomException("CHECKSUM_GEN_FAILED", "Gateway Status API error!!!");
        }
  	    }

    @Override
    public boolean isActive() {
        return ACTIVE;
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
        return UriComponentsBuilder.fromHttpUrl(baseurl).queryParam(ORIGINAL_RETURN_URL_KEY, callbackUrl).build().toUriString();
    }

    @Override
    public String generateRedirectFormData(Transaction transaction) {
        return null;
    }

    
    @Override
	public Refund initiateRefund(Refund refundRequest) {
		try {
			Gson gson = new Gson();
			String merchantId = MERCHANT_ID;
			RefundTransaction refundTxn = enrichmentService.enrichRefundTransaction(refundRequest,merchantId);
			String refundJson = gson.toJson(refundTxn);
			log.info("Request json : {}",refundTxn);
			System.out.println("Request json string:" + refundJson);
			System.out.println("Request json :" + refundTxn.toString());
			String encryptedData, decryptedData = "";
			String decryptResponsee = "";
			String serverResp = "";
			encryptedData = AuthEncryption.getAuthEncrypted(refundJson, AUTH_ENCRYPT_KEY);
			serverResp = AipayService.processRefund(merchantId, encryptedData, REFUND_API);
			if ((serverResp != null) && (serverResp.startsWith(PREFIX_ENC_DATA))) {
				decryptResponsee = serverResp.split(SPLIT_AMP_MERCH_ID)[0];
				String decryptResponse = decryptResponsee.split(ENC_DATA_EQUALS)[1];

				System.out.println("serrResp---: " + decryptResponse);

				decryptedData = AuthEncryption.getAuthDecrypted(decryptResponse, AUTH_DECRYPT_KEY);
				System.out.println(LOG_DECRYPTED_DATA + decryptedData);
				RefundResponseParser resp = objectMapper.readValue(decryptedData, RefundResponseParser.class);
				return transformRawRefundResponse(resp, refundRequest);

			} else {
				System.out.println("Something Went Wrong!");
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

			String merchantId = MERCHANT_ID;
			RefundTransaction refundTxn = enrichmentService.enrichRefundStatusTransaction(refundRequest, merchantId);

			String statusRequestJson = gson.toJson(refundTxn);
			log.info("Refund Status Request JSON: {}", statusRequestJson);

			String encryptedData = AuthEncryption.getAuthEncrypted(statusRequestJson,
					AUTH_ENCRYPT_KEY);

			String serverResp = AipayService.getTransactionStatus(merchantId, encryptedData, REFUND_STATUS_API);

			if (serverResp == null || !serverResp.startsWith(PREFIX_ENC_DATA)) {
				throw new CustomException(null, "Invalid response from Refund Status API");
			}

			String encData = serverResp.split(SPLIT_AMP_MERCH_ID)[0].replace(ENC_DATA_EQUALS, "");

			String decryptedData = AuthEncryption.getAuthDecrypted(encData, AUTH_DECRYPT_KEY);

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