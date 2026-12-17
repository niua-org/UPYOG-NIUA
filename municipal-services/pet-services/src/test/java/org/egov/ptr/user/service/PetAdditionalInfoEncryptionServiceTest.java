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
import org.egov.ptr.models.PetAdditionalContactInfo;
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
	void sanitize_trimsAllowedContactFields() {
		Map<String, Object> sanitized = service.sanitize(
				Map.of("emailId", " citizen@example.com ", "alternateMobileNo", " 9876543210 "));

		assertThat(sanitized).containsExactly(Map.entry("emailId", "citizen@example.com"),
				Map.entry("alternateMobileNo", "9876543210"));
	}

	@Test
	void sanitize_rejectsUnapprovedFields() {
		assertThatThrownBy(() -> service.sanitize(Map.of("emailId", "citizen@example.com", "name", "Citizen")))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.INVALID_ADDITIONAL_INFO);
	}

	@Test
	void encrypt_encryptsOnlyApplicationContactFields() throws Exception {
		PetAdditionalContactInfo encrypted = PetAdditionalContactInfo.builder().id("PTR-1")
				.emailId("cipher-email").alternateMobileNo("cipher-mobile").build();
		when(encryptionService.encryptJson(any(PetAdditionalContactInfo.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetAdditionalContactInfo.class))).thenReturn(encrypted);

		Map<String, Object> result = service.encrypt(
				Map.of("emailId", "citizen@example.com", "alternateMobileNo", "9876543210"), "PTR-1");

		assertThat(result).containsExactly(Map.entry("emailId", "cipher-email"),
				Map.entry("alternateMobileNo", "cipher-mobile"));
	}

	@Test
	void decrypt_returnsPlainContactFields() throws Exception {
		PetAdditionalContactInfo decrypted = PetAdditionalContactInfo.builder().id("PTR-1")
				.emailId("citizen@example.com").alternateMobileNo("9876543210").build();
		when(encryptionService.decryptJson(any(RequestInfo.class), any(), eq("PTRApplicantContactInfoDecrypDisabled"),
				eq("PTRApplicantContactInfoDecryptionDisabled"), eq(PetAdditionalContactInfo.class)))
				.thenReturn(List.of(decrypted));

		Map<String, Object> result = service.decrypt(
				Map.of("emailId", "cipher-email", "alternateMobileNo", "cipher-mobile"), "PTR-1",
				RequestInfo.builder().build());

		assertThat(result).containsExactly(Map.entry("emailId", "citizen@example.com"),
				Map.entry("alternateMobileNo", "9876543210"));
	}
}
