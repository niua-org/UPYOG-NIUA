package org.egov.ptr.user.service;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.encryption.EncryptionService;
import org.egov.ptr.models.PetAdditionalContactInfo;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class PetAdditionalInfoEncryptionService {

	private static final String ENCRYPTION_KEY = "PTRApplicantContactInfo";
	private static final String PLAIN_DECRYPTION_KEY = "PTRApplicantContactInfoDecrypDisabled";
	private static final String PLAIN_DECRYPTION_PURPOSE = "PTRApplicantContactInfoDecryptionDisabled";
	private static final String ABAC_DECRYPTION_PURPOSE = "PTRApplicantContactInfoSearch";
	private static final Set<String> ALLOWED_FIELDS = Set.of("emailId", "alternateMobileNo");
	private static final int MAX_EMAIL_LENGTH = 254;
	private static final int MAX_ALTERNATE_MOBILE_LENGTH = 32;

	private final EncryptionService encryptionService;
	private final String stateLevelTenantId;
	private final boolean abacEnabled;

	public PetAdditionalInfoEncryptionService(EncryptionService encryptionService,
			@Value("${state.level.tenant.id}") String stateLevelTenantId,
			@Value("${ptr.decryption.abac.enabled:false}") boolean abacEnabled) {
		this.encryptionService = encryptionService;
		this.stateLevelTenantId = stateLevelTenantId;
		this.abacEnabled = abacEnabled;
	}

	/**
	 * Validates and normalizes contact fields deliberately submitted under additionalInfo instead of egov-user.
	 *
	 * @param additionalInfo optional application-only contact details
	 * @return normalized allowed fields, or {@code null} when no contact fields were supplied
	 */
	public Map<String, Object> sanitize(Map<String, Object> additionalInfo) {
		if (additionalInfo == null || additionalInfo.isEmpty()) {
			return null;
		}
		if (!ALLOWED_FIELDS.containsAll(additionalInfo.keySet())) {
			throw invalidAdditionalInfo();
		}

		Map<String, Object> sanitized = new LinkedHashMap<>();
		String emailId = readString(additionalInfo.get("emailId"));
		if (emailId != null) {
			if (emailId.length() > MAX_EMAIL_LENGTH) {
				throw invalidAdditionalInfo();
			}
			sanitized.put("emailId", emailId);
		}
		String alternateMobileNo = readString(additionalInfo.get("alternateMobileNo"));
		if (alternateMobileNo != null) {
			if (alternateMobileNo.length() > MAX_ALTERNATE_MOBILE_LENGTH) {
				throw invalidAdditionalInfo();
			}
			sanitized.put("alternateMobileNo", alternateMobileNo);
		}
		return sanitized.isEmpty() ? null : sanitized;
	}

	/**
	 * Encrypts allowed application-only contact fields before they are sent to the persister.
	 *
	 * @param additionalInfo normalized contact fields
	 * @param applicationId registration id used by the encryption policy
	 * @return encrypted JSONB values, or {@code null} when there are no contact fields
	 */
	public Map<String, Object> encrypt(Map<String, Object> additionalInfo, String applicationId) {
		if (additionalInfo == null || additionalInfo.isEmpty()) {
			return null;
		}
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		PetAdditionalContactInfo contactInfo = PetAdditionalContactInfo.builder().id(applicationId)
				.emailId((String) additionalInfo.get("emailId"))
				.alternateMobileNo((String) additionalInfo.get("alternateMobileNo")).build();
		PetAdditionalContactInfo encrypted;
		try {
			encrypted = encryptionService.encryptJson(contactInfo, ENCRYPTION_KEY, stateLevelTenantId,
					PetAdditionalContactInfo.class);
		} catch (IOException ex) {
			log.error("Failed to encrypt additional contact details for applicationId={}", applicationId, ex);
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		if (encrypted == null) {
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		return toMap(encrypted);
	}

	/**
	 * Decrypts application-only contact fields for a detail response.
	 *
	 * @param additionalInfo encrypted JSONB values
	 * @param applicationId registration id used by the encryption policy
	 * @param requestInfo caller context for the encryption service
	 * @return decrypted contact fields, or {@code null} when there are no contact fields
	 */
	public Map<String, Object> decrypt(Map<String, Object> additionalInfo, String applicationId,
			RequestInfo requestInfo) {
		if (additionalInfo == null || additionalInfo.isEmpty()) {
			return null;
		}
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
		if (!ALLOWED_FIELDS.containsAll(additionalInfo.keySet())) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					"Stored additional contact details contain unsupported fields");
		}
		PetAdditionalContactInfo encrypted = PetAdditionalContactInfo.builder().id(applicationId)
				.emailId(readStoredString(additionalInfo.get("emailId")))
				.alternateMobileNo(readStoredString(additionalInfo.get("alternateMobileNo"))).build();
		String key = abacEnabled ? ENCRYPTION_KEY : PLAIN_DECRYPTION_KEY;
		String purpose = abacEnabled ? ABAC_DECRYPTION_PURPOSE : PLAIN_DECRYPTION_PURPOSE;
		Object result;
		try {
			result = encryptionService.decryptJson(requestInfo, Collections.singletonList(encrypted), key, purpose,
					PetAdditionalContactInfo.class);
		} catch (IOException ex) {
			log.error("Failed to decrypt additional contact details for applicationId={}", applicationId, ex);
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
		if (!(result instanceof List<?> decrypted) || decrypted.isEmpty()
				|| !(decrypted.get(0) instanceof PetAdditionalContactInfo contactInfo)) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
		return toMap(contactInfo);
	}

	private Map<String, Object> toMap(PetAdditionalContactInfo contactInfo) {
		Map<String, Object> values = new LinkedHashMap<>();
		if (StringUtils.isNotBlank(contactInfo.getEmailId())) {
			values.put("emailId", contactInfo.getEmailId());
		}
		if (StringUtils.isNotBlank(contactInfo.getAlternateMobileNo())) {
			values.put("alternateMobileNo", contactInfo.getAlternateMobileNo());
		}
		return values.isEmpty() ? null : values;
	}

	private String readString(Object value) {
		if (value == null) {
			return null;
		}
		if (!(value instanceof String text)) {
			throw invalidAdditionalInfo();
		}
		return StringUtils.trimToNull(text);
	}

	private String readStoredString(Object value) {
		if (value == null) {
			return null;
		}
		if (!(value instanceof String text)) {
			log.error("Stored additional contact field has a non-string value");
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					"Stored additional contact details are invalid");
		}
		return text;
	}

	private CustomException invalidAdditionalInfo() {
		return new CustomException(PTRConstants.INVALID_ADDITIONAL_INFO, PTRConstants.INVALID_ADDITIONAL_INFO_MESSAGE);
	}
}
