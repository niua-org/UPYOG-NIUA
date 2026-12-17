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
	private static final Set<String> ALLOWED_FIELDS = Set.of("emailId");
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
	 * Validates and normalizes email deliberately submitted under additionalInfo instead of egov-user.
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
		return sanitized.isEmpty() ? null : sanitized;
	}

	/** Validates and normalizes the alternate mobile stored outside additionalInfo. */
	public String sanitizeAlternateMobileNo(String alternateMobileNo) {
		String sanitized = readString(alternateMobileNo);
		if (sanitized != null && sanitized.length() > MAX_ALTERNATE_MOBILE_LENGTH) {
			throw new CustomException(PTRConstants.INVALID_ALTERNATE_MOBILE_NO,
					PTRConstants.INVALID_ALTERNATE_MOBILE_NO_MESSAGE);
		}
		return sanitized;
	}

	/**
	 * Encrypts the allowed application-only email before it is sent to the persister.
	 *
	 * @param additionalInfo normalized contact fields
	 * @param applicationId registration id used by the encryption policy
	 * @return encrypted JSONB values, or {@code null} when there are no contact fields
	 */
	public Map<String, Object> encrypt(Map<String, Object> additionalInfo, String applicationId) {
		if (additionalInfo == null || additionalInfo.isEmpty()) {
			return null;
		}
		if (!ALLOWED_FIELDS.containsAll(additionalInfo.keySet())) {
			throw invalidAdditionalInfo();
		}
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		PetAdditionalContactInfo contactInfo = PetAdditionalContactInfo.builder().id(applicationId)
				.emailId((String) additionalInfo.get("emailId")).build();
		PetAdditionalContactInfo encrypted = encryptContact(contactInfo, applicationId);
		if (StringUtils.isBlank(encrypted.getEmailId())) {
			throw encryptionFailed();
		}
		return Map.of("emailId", encrypted.getEmailId());
	}

	/**
	 * Encrypts the alternate mobile stored in its dedicated registration column.
	 */
	public String encryptAlternateMobileNo(String alternateMobileNo, String applicationId) {
		String sanitized = sanitizeAlternateMobileNo(alternateMobileNo);
		if (sanitized == null) {
			return null;
		}
		PetAdditionalContactInfo contactInfo = PetAdditionalContactInfo.builder().id(applicationId)
				.alternateMobileNo(sanitized).build();
		String encrypted = encryptContact(contactInfo, applicationId).getAlternateMobileNo();
		if (StringUtils.isBlank(encrypted)) {
			throw encryptionFailed();
		}
		return encrypted;
	}

	private PetAdditionalContactInfo encryptContact(PetAdditionalContactInfo contactInfo, String applicationId) {
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		try {
			PetAdditionalContactInfo encrypted = encryptionService.encryptJson(contactInfo, ENCRYPTION_KEY,
					stateLevelTenantId, PetAdditionalContactInfo.class);
			if (encrypted == null) {
				throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
						PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
			}
			return encrypted;
		} catch (IOException ex) {
			log.error("Failed to encrypt additional contact details for applicationId={}", applicationId, ex);
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
	}

	/**
	 * Decrypts the email stored under additionalInfo for a detail response.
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
				.emailId(readStoredString(additionalInfo.get("emailId"))).build();
		String emailId = decryptContact(encrypted, applicationId, requestInfo).getEmailId();
		if (StringUtils.isBlank(emailId)) {
			throw decryptionFailed();
		}
		return Map.of("emailId", emailId);
	}

	/**
	 * Decrypts the alternate mobile stored in its dedicated registration column.
	 */
	public String decryptAlternateMobileNo(String alternateMobileNo, String applicationId, RequestInfo requestInfo) {
		if (StringUtils.isBlank(alternateMobileNo)) {
			return null;
		}
		PetAdditionalContactInfo encrypted = PetAdditionalContactInfo.builder().id(applicationId)
				.alternateMobileNo(alternateMobileNo).build();
		String decrypted = decryptContact(encrypted, applicationId, requestInfo).getAlternateMobileNo();
		if (StringUtils.isBlank(decrypted)) {
			throw decryptionFailed();
		}
		return decrypted;
	}

	private PetAdditionalContactInfo decryptContact(PetAdditionalContactInfo encrypted, String applicationId,
			RequestInfo requestInfo) {
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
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
		return contactInfo;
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

	private CustomException encryptionFailed() {
		return new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
				PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
	}

	private CustomException decryptionFailed() {
		return new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
				PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
	}
}
