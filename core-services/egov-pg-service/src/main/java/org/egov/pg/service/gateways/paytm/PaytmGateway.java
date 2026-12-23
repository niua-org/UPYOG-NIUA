package org.egov.pg.service.gateways.paytm;

import com.paytm.pg.merchant.*;
import lombok.extern.slf4j.Slf4j;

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
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponents;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

@Service
@Slf4j
public class PaytmGateway implements Gateway {

    private static final String gatewayName = "PAYTM";
    private final String mid;
    private final String merchantKey;
    private final String merchantUrlDebit;
    private final String merchantUrlStatus;
    private final String industryTypeId;
    private final String channelId;
    private final String website;

    private final boolean active;

    private RestTemplate restTemplate;

    @Autowired
    public PaytmGateway(RestTemplate restTemplate, Environment environment) {
        this.restTemplate = restTemplate;

        active = Boolean.valueOf(environment.getRequiredProperty("paytm.active"));
        mid = environment.getRequiredProperty("paytm.merchant.id");
        merchantKey = environment.getRequiredProperty("paytm.merchant.secret.key");
        industryTypeId = environment.getRequiredProperty("paytm.merchant.industry.type");
        channelId = environment.getRequiredProperty("paytm.merchant.channel.id");
        website = environment.getRequiredProperty("paytm.merchant.website");
        merchantUrlDebit = environment.getRequiredProperty("paytm.url.debit");
        merchantUrlStatus = environment.getRequiredProperty("paytm.url.status");

    }

    @Override
    public URI generateRedirectURI(Transaction transaction) {
        TreeMap<String, String> paramMap = new TreeMap<>();
        paramMap.put("MID", mid);
        paramMap.put("ORDER_ID", transaction.getTxnId());
        paramMap.put("CUST_ID", transaction.getUser().getUserName());
        paramMap.put("INDUSTRY_TYPE_ID", industryTypeId);
        paramMap.put("CHANNEL_ID", channelId);
        paramMap.put("TXN_AMOUNT", Utils.formatAmtAsRupee(transaction.getTxnAmount()));
        paramMap.put("WEBSITE", website);
        paramMap.put("EMAIL", transaction.getUser().getEmailId());
        paramMap.put("MOBILE_NO", transaction.getUser().getMobileNumber());
        paramMap.put("CALLBACK_URL", transaction.getCallbackUrl());

        try {

            String checkSum = CheckSumServiceHelper.getCheckSumServiceHelper().genrateCheckSum(merchantKey, paramMap);
            paramMap.put("CHECKSUMHASH", checkSum);

            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            paramMap.forEach((key, value) -> params.put(key, Collections.singletonList(value)));


            UriComponents uriComponents = UriComponentsBuilder.fromHttpUrl(merchantUrlDebit).queryParams
                    (params).build().encode();

            return uriComponents.toUri();
        } catch (Exception e) {
            log.error("Paytm Checksum generation failed", e);
            throw new CustomException("CHECKSUM_GEN_FAILED", "Hash generation failed, gateway redirect URI cannot be generated");
        }
    }

    @Override
    public Transaction fetchStatus(Transaction currentStatus, Map<String, String> params) {
        TreeMap<String, String> treeMap = new TreeMap<>();
        treeMap.put("MID", mid);
        treeMap.put("ORDER_ID", currentStatus.getTxnId());

        try {
            String checkSum = CheckSumServiceHelper.getCheckSumServiceHelper().genrateCheckSum(merchantKey, treeMap);
            treeMap.put("CHECKSUMHASH", checkSum);

            HttpHeaders httpHeaders = new HttpHeaders();
            httpHeaders.add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON.toString());

            HttpEntity<Map<String, String>> httpEntity = new HttpEntity<>(treeMap, httpHeaders);

            ResponseEntity<PaytmResponse> response = restTemplate.postForEntity(merchantUrlStatus, httpEntity,
                    PaytmResponse.class);

            return transformRawResponse(response.getBody(), currentStatus);

        } catch (RestClientException e) {
            log.error("Unable to fetch status from Paytm gateway", e);
            throw new CustomException("UNABLE_TO_FETCH_STATUS", "Unable to fetch status from Paytm gateway");
        } catch (Exception e) {
            log.error("Paytm Checksum generation failed", e);
            throw new CustomException("CHECKSUM_GEN_FAILED", "Hash generation failed, gateway redirect URI cannot be generated");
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
        return "ORDERID";
    }

    private Transaction transformRawResponse(PaytmResponse resp, Transaction currentStatus) {

        Transaction.TxnStatusEnum status = Transaction.TxnStatusEnum.PENDING;

        if (resp.getStatus().equalsIgnoreCase("TXN_SUCCESS"))
            status = Transaction.TxnStatusEnum.SUCCESS;
        else if (resp.getStatus().equalsIgnoreCase("TXN_FAILURE"))
            status = Transaction.TxnStatusEnum.FAILURE;

        return Transaction.builder()
                .txnId(currentStatus.getTxnId())
                .txnAmount(Utils.formatAmtAsRupee(resp.getTxnAmount()))
                .txnStatus(status)
                .gatewayTxnId(resp.getTxnId())
                .gatewayPaymentMode(resp.getPaymentMode())
                .gatewayStatusCode(resp.getRespCode())
                .gatewayStatusMsg(resp.getRespMsg())
                .responseJson(resp)
                .build();


    }

    @Override
    public String generateRedirectFormData(Transaction transaction) {
        return null;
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