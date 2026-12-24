package org.egov.ptr.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.encryption.EncryptionService;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PetAdditionalInfoEncryptionServiceTest {

	@Mock
	private EncryptionService encryptionService;

	private PetAdditionalInfoEncryptionService service;

	@BeforeEach
	void setUp() {
		service = new PetAdditionalInfoEncryptionService(encryptionService, "pg", false);
	}

	@Test
	void sanitize_trimsEmail() {
		Map<String, Object> sanitized = service.sanitize(Map.of("emailId", " citizen@example.com "));

		assertThat(sanitized).containsExactly(Map.entry("emailId", "citizen@example.com"));
	}

	@Test
	void sanitize_rejectsAlternateMobileInAdditionalInfo() {
		assertThatThrownBy(() -> service.sanitize(Map.of("alternateMobileNo", "9876543210")))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.INVALID_ADDITIONAL_INFO);
	}

	@Test
	void sanitizeAlternateMobileNo_trimsAndValidates() {
		assertThat(service.sanitizeAlternateMobileNo(" 9876543210 ")).isEqualTo("9876543210");
		assertThatThrownBy(() -> service.sanitizeAlternateMobileNo("x".repeat(33)))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.INVALID_ALTERNATE_MOBILE_NO);
	}

	@Test
	void encrypt_encryptsOnlyEmailInAdditionalInfo() throws Exception {
		PetRegistrationApplication encrypted = PetRegistrationApplication.builder().id("PTR-1").emailId("cipher-email")
				.build();
		when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class))).thenReturn(encrypted);

		Map<String, Object> result = service.encrypt(Map.of("emailId", "citizen@example.com"), "PTR-1");

		assertThat(result).containsExactly(Map.entry("emailId", "cipher-email"));
	}

	@Test
	void encrypt_throwsWhenEmailCipherIsMissing() throws Exception {
		PetRegistrationApplication encrypted = PetRegistrationApplication.builder().id("PTR-1").build();
		when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class))).thenReturn(encrypted);

		assertThatThrownBy(() -> service.encrypt(Map.of("emailId", "citizen@example.com"), "PTR-1"))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.PET_CONTACT_ENCRYPTION_FAILED);
	}

	@Test
	void encryptAlternateMobileNo_encryptsSeparateColumnValue() throws Exception {
		PetRegistrationApplication encrypted = PetRegistrationApplication.builder().id("PTR-1")
				.alternateMobileNo("cipher-mobile").build();
		when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class))).thenReturn(encrypted);

		assertThat(service.encryptAlternateMobileNo("9876543210", "PTR-1")).isEqualTo("cipher-mobile");
	}

	@Test
	void decrypt_returnsEmailFromAdditionalInfo() throws Exception {
		PetRegistrationApplication decrypted = PetRegistrationApplication.builder().id("PTR-1")
				.emailId("citizen@example.com").build();
		when(encryptionService.decryptJson(any(RequestInfo.class), any(), eq("PTRApplicantContactInfoDecrypDisabled"),
				eq("PTRApplicantContactInfoDecryptionDisabled"), eq(PetRegistrationApplication.class)))
				.thenReturn(List.of(decrypted));

		Map<String, Object> result = service.decrypt(Map.of("emailId", "cipher-email"), "PTR-1",
				RequestInfo.builder().build());

		assertThat(result).containsExactly(Map.entry("emailId", "citizen@example.com"));
	}

	@Test
	void decryptAlternateMobileNo_returnsPlainValueFromSeparateColumn() throws Exception {
		PetRegistrationApplication decrypted = PetRegistrationApplication.builder().id("PTR-1")
				.alternateMobileNo("9876543210").build();
		when(encryptionService.decryptJson(any(RequestInfo.class), any(), eq("PTRApplicantContactInfoDecrypDisabled"),
				eq("PTRApplicantContactInfoDecryptionDisabled"), eq(PetRegistrationApplication.class)))
				.thenReturn(List.of(decrypted));

		assertThat(service.decryptAlternateMobileNo("cipher-mobile", "PTR-1", RequestInfo.builder().build()))
				.isEqualTo("9876543210");
	}
}
