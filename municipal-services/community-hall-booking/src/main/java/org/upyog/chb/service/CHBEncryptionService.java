package org.upyog.chb.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.util.EncryptionDecryptionUtil;
import org.upyog.chb.web.models.ApplicantDetail;
import org.upyog.chb.web.models.VenueBookingDetail;
import org.upyog.chb.web.models.VenueBookingRequest;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class CHBEncryptionService {

	private final EncryptionDecryptionUtil encryptionDecryptionUtil;
	private final RestTemplate restTemplate;
	private final CommunityHallBookingConfiguration config;

	public CHBEncryptionService(EncryptionDecryptionUtil encryptionDecryptionUtil,
			RestTemplate restTemplate,
			CommunityHallBookingConfiguration config) {
		this.encryptionDecryptionUtil = encryptionDecryptionUtil;
		this.restTemplate = restTemplate;
		this.config = config;
	}

	@SuppressWarnings("unchecked")
	public String encrypt(String value, String tenantId) {
		if (StringUtils.isBlank(value)) {
			return null;
		}
		String effectiveTenant = StringUtils.isNotBlank(config.getStateLevelTenantId())
				? config.getStateLevelTenantId()
				: tenantId;
		Map<String, Object> encReq = new LinkedHashMap<>();
		encReq.put("tenantId", effectiveTenant);
		encReq.put("type", "Normal");
		encReq.put("value", value);

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("encryptionRequests", Collections.singletonList(encReq));

		StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncEncryptEndpoint());
		List<?> list = restTemplate.postForObject(uri.toString(), body, List.class);
		if (list != null && !list.isEmpty() && list.get(0) instanceof String cipher) {
			return cipher;
		}
		throw new CustomException("CHB_ENCRYPTION_FAILED", "Unexpected response from egov-enc-service");
	}

	@SuppressWarnings("unchecked")
	public List<String> decryptBatch(List<String> cipherTexts) {
		if (cipherTexts == null || cipherTexts.isEmpty()) {
			return Collections.emptyList();
		}
		try {
			StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncDecryptEndpoint());
			List<?> list = restTemplate.postForObject(uri.toString(), cipherTexts, List.class);
			if (list != null && list.size() == cipherTexts.size()) {
				List<String> result = new ArrayList<>(list.size());
				for (Object item : list) {
					result.add(item instanceof String plain ? plain : null);
				}
				return result;
			}
		} catch (Exception ex) {
			log.warn("Failed to batch-decrypt sensitive fields: {}", ex.getMessage());
		}
		return Collections.nCopies(cipherTexts.size(), null);
	}

	public VenueBookingDetail encryptObject(VenueBookingRequest bookingRequest) {
		ApplicantDetail applicantDetail = bookingRequest.getVenueBookingApplication().getApplicantDetail();
		log.info("Applicant detail before encyption : " + applicantDetail.getApplicantMobileNo());
		applicantDetail = encryptionDecryptionUtil.encryptObject(applicantDetail,
				CommunityHallBookingConstants.CHB_APPLICANT_DETAIL_ENCRYPTION_KEY, ApplicantDetail.class);
		log.info("Applicant detail after encyption : " + applicantDetail.getApplicantMobileNo());
		bookingRequest.getVenueBookingApplication().setApplicantDetail(applicantDetail);
		return bookingRequest.getVenueBookingApplication();
	}
	
	
	public VenueBookingDetail decryptObject(VenueBookingDetail bookingDetail, RequestInfo requestInfo) {
		ApplicantDetail applicantDetail = bookingDetail.getApplicantDetail();
		log.info("Applicant detail before decryption : " + applicantDetail.getApplicantMobileNo());
		applicantDetail = encryptionDecryptionUtil.decryptObject(applicantDetail, 
				CommunityHallBookingConstants.CHB_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, ApplicantDetail.class, requestInfo);
				
		log.info("Applicant detail after decryption : " + applicantDetail.getApplicantMobileNo());
		bookingDetail.setApplicantDetail(applicantDetail);

		return bookingDetail;
	}
	
	public List<VenueBookingDetail> decryptObject(List<VenueBookingDetail> bookingDetails, RequestInfo requestInfo) {
		Map<String, VenueBookingDetail> applicantDetailMap = bookingDetails.stream().collect(
				Collectors.toMap(VenueBookingDetail::getBookingId, Function.identity()));
		
		List<ApplicantDetail> applicantDetails = bookingDetails.stream().map(VenueBookingDetail::getApplicantDetail).toList();
		
		log.info("Applicant detail before decryption : " + applicantDetails.get(0).getApplicantMobileNo());
		applicantDetails = encryptionDecryptionUtil.decryptObject(applicantDetails, 
				CommunityHallBookingConstants.CHB_APPLICANT_DETAIL_PLAIN_DECRYPTION_KEY, ApplicantDetail.class, requestInfo);
		
		applicantDetails.forEach(detail -> {
			if(applicantDetailMap.containsKey(detail.getBookingId())) {
				applicantDetailMap.get(detail.getBookingId()).setApplicantDetail(detail);
			}
		});
				
		log.info("Applicant detail after decryption : " + applicantDetails.get(0).getApplicantMobileNo());

		return bookingDetails;
	}

}
