package org.egov.ptr.user.service;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.encryption.EncryptionService;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * Validates and encrypts application-only contact details before persistence,
 * and decrypts them for detail responses under the configured access policy.
 */
@Service
@Slf4j
public class PetAdditionalInfoEncryptionService {

	private final EncryptionService encryptionService;
	private final String stateLevelTenantId;
	private final boolean abacEnabled;

	/**
	 * Creates the contact encryption service.
	 *
	 * @param encryptionService encryption client for application contact fields
	 * @param stateLevelTenantId tenant used by the encryption policy
	 * @param abacEnabled whether decryption enforces role-based access
	 */
	public PetAdditionalInfoEncryptionService(EncryptionService encryptionService,
			@Value("${state.level.tenant.id}") String stateLevelTenantId,
			@Value("${ptr.decryption.abac.enabled}") boolean abacEnabled) {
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
		if (!PTRConstants.PET_ADDITIONAL_INFO_FIELDS.containsAll(additionalInfo.keySet())) {
			throw invalidAdditionalInfo();
		}

		Map<String, Object> sanitized = new LinkedHashMap<>();
		String emailId = readString(additionalInfo.get("emailId"));
		if (emailId != null) {
			if (emailId.length() > PTRConstants.PET_MAX_EMAIL_LENGTH) {
				throw invalidAdditionalInfo();
			}
			sanitized.put("emailId", emailId);
		}
		return sanitized.isEmpty() ? null : sanitized;
	}

	/** Validates and normalizes the alternate mobile stored outside additionalInfo. */
	public String sanitizeAlternateMobileNo(String alternateMobileNo) {
		String sanitized = readString(alternateMobileNo);
		if (sanitized != null && sanitized.length() > PTRConstants.PET_MAX_ALTERNATE_MOBILE_LENGTH) {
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
		if (!PTRConstants.PET_ADDITIONAL_INFO_FIELDS.containsAll(additionalInfo.keySet())) {
			throw invalidAdditionalInfo();
		}
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		PetRegistrationApplication contactInfo = PetRegistrationApplication.builder().id(applicationId)
				.emailId((String) additionalInfo.get("emailId")).build();
		PetRegistrationApplication encrypted = encryptContact(contactInfo, applicationId);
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
		PetRegistrationApplication contactInfo = PetRegistrationApplication.builder().id(applicationId)
				.alternateMobileNo(sanitized).build();
		String encrypted = encryptContact(contactInfo, applicationId).getAlternateMobileNo();
		if (StringUtils.isBlank(encrypted)) {
			throw encryptionFailed();
		}
		return encrypted;
	}

	/** Encrypts application contact fields and reports encryption failures. */
	private PetRegistrationApplication encryptContact(PetRegistrationApplication contactInfo, String applicationId) {
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
					PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
		}
		try {
			PetRegistrationApplication encrypted = encryptionService.encryptJson(contactInfo, PTRConstants.PET_CONTACT_ENCRYPTION_KEY,
					stateLevelTenantId, PetRegistrationApplication.class);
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
		if (!PTRConstants.PET_ADDITIONAL_INFO_FIELDS.containsAll(additionalInfo.keySet())) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					"Stored additional contact details contain unsupported fields");
		}
		PetRegistrationApplication encrypted = PetRegistrationApplication.builder().id(applicationId)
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
		PetRegistrationApplication encrypted = PetRegistrationApplication.builder().id(applicationId)
				.alternateMobileNo(alternateMobileNo).build();
		String decrypted = decryptContact(encrypted, applicationId, requestInfo).getAlternateMobileNo();
		if (StringUtils.isBlank(decrypted)) {
			throw decryptionFailed();
		}
		return decrypted;
	}

	/** Decrypts application contact fields under the configured access policy. */
	private PetRegistrationApplication decryptContact(PetRegistrationApplication encrypted, String applicationId,
			RequestInfo requestInfo) {
		if (StringUtils.isBlank(applicationId)) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
		String key = abacEnabled ? PTRConstants.PET_CONTACT_ENCRYPTION_KEY : PTRConstants.PET_CONTACT_PLAIN_DECRYPTION_KEY;
		String purpose = abacEnabled ? PTRConstants.PET_CONTACT_ABAC_DECRYPTION_PURPOSE
				: PTRConstants.PET_CONTACT_PLAIN_DECRYPTION_PURPOSE;
		Object result;
		try {
			result = encryptionService.decryptJson(requestInfo, Collections.singletonList(encrypted), key, purpose,
					PetRegistrationApplication.class);
		} catch (IOException ex) {
			log.error("Failed to decrypt additional contact details for applicationId={}", applicationId, ex);
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
		if (!(result instanceof List<?> decrypted) || decrypted.isEmpty()
				|| !(decrypted.get(0) instanceof PetRegistrationApplication contactInfo)) {
			throw new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
					PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
		}
		return contactInfo;
	}

	/** Validates and trims a submitted contact value. */
	private String readString(Object value) {
		if (value == null) {
			return null;
		}
		if (!(value instanceof String text)) {
			throw invalidAdditionalInfo();
		}
		return StringUtils.trimToNull(text);
	}

	/** Validates the type of an encrypted contact value read from storage. */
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

	/** Builds the error for unsupported or invalid submitted contact fields. */
	private CustomException invalidAdditionalInfo() {
		return new CustomException(PTRConstants.INVALID_ADDITIONAL_INFO, PTRConstants.INVALID_ADDITIONAL_INFO_MESSAGE);
	}

	/** Builds the error returned when contact encryption fails. */
	private CustomException encryptionFailed() {
		return new CustomException(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED,
				PTRConstants.PET_CONTACT_ENCRYPTION_FAILED_MESSAGE);
	}

	/** Builds the error returned when contact decryption fails. */
	private CustomException decryptionFailed() {
		return new CustomException(PTRConstants.PET_CONTACT_DECRYPTION_FAILED,
				PTRConstants.PET_CONTACT_DECRYPTION_FAILED_MESSAGE);
	}
}
