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
import org.upyog.chb.config.CommunityHallBookingConfiguration;
import org.upyog.chb.constants.CommunityHallBookingConstants;
import org.upyog.chb.repository.ServiceRequestRepository;
import org.upyog.chb.util.EncryptionDecryptionUtil;
import org.upyog.chb.web.models.ApplicantDetail;
import org.upyog.chb.web.models.VenueBookingDetail;
import org.upyog.chb.web.models.VenueBookingRequest;

import lombok.extern.slf4j.Slf4j;

/**
 * Handles field-level and object-level encryption and decryption for Community Hall Booking
 * applicant and bank details using {@code egov-enc-service}.
 */
@Service
@Slf4j
public class CHBEncryptionService {

	private final EncryptionDecryptionUtil encryptionDecryptionUtil;
	private final ServiceRequestRepository serviceRequestRepository;
	private final CommunityHallBookingConfiguration config;

	/**
	 * Creates the encryption service with required collaborators.
	 *
	 * @param encryptionDecryptionUtil helper for model-level encryption and decryption
	 * @param serviceRequestRepository repository for calling external HTTP endpoints
	 * @param config                   module configuration holding encryption service endpoints
	 */
	public CHBEncryptionService(EncryptionDecryptionUtil encryptionDecryptionUtil,
			ServiceRequestRepository serviceRequestRepository,
			CommunityHallBookingConfiguration config) {
		this.encryptionDecryptionUtil = encryptionDecryptionUtil;
		this.serviceRequestRepository = serviceRequestRepository;
		this.config = config;
	}

	/**
	 * Encrypts a single plaintext string via {@code egov-enc-service}.
	 *
	 * @param value    plaintext value to encrypt
	 * @param tenantId fallback tenant ID when state-level tenant is not configured
	 * @return encrypted ciphertext, or {@code null} if {@code value} is blank
	 * @throws CustomException if the encryption service returns an unexpected response
	 */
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
		List<?> list = serviceRequestRepository.fetchListResult(uri, body);
		if (list != null && !list.isEmpty() && list.get(0) instanceof String cipher) {
			return cipher;
		}
		throw new CustomException("CHB_ENCRYPTION_FAILED", "Unexpected response from egov-enc-service");
	}

	/**
	 * Batch-decrypts a list of ciphertext strings via {@code egov-enc-service}.
	 *
	 * @param cipherTexts list of encrypted values in request order
	 * @return list of decrypted plaintext values aligned by index; entries are {@code null} on failure
	 */
	public List<String> decryptBatch(List<String> cipherTexts) {
		if (cipherTexts == null || cipherTexts.isEmpty()) {
			return Collections.emptyList();
		}
		try {
			StringBuilder uri = new StringBuilder(config.getEncHost()).append(config.getEncDecryptEndpoint());
			List<?> list = serviceRequestRepository.fetchListResult(uri, cipherTexts);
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

	/**
	 * Encrypts the {@link ApplicantDetail} embedded inside the booking request before publishing to Kafka.
	 *
	 * @param bookingRequest booking request whose applicant details will be encrypted in place
	 * @return the updated {@link VenueBookingDetail}
	 */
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
