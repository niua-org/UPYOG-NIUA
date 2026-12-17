package org.egov.ptr.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.User;
import org.egov.encryption.EncryptionService;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.PetAdditionalContactInfo;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.user.mapper.UserAddressMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PetIdentityServiceAdditionalInfoTest {

	@Mock
	private UserIdentityResolutionService resolutionService;

	@Mock
	private EncryptionService encryptionService;

	private PetIdentityService service;
	private final RequestInfo requestInfo = RequestInfo.builder().build();

	@BeforeEach
	void setUp() {
		PetConfiguration configuration = PetConfiguration.builder().userAutoCreate(true).addressAutoCreate(true).build();
		PetAdditionalInfoEncryptionService additionalInfoService =
				new PetAdditionalInfoEncryptionService(encryptionService, "pg", false);
		service = new PetIdentityService(resolutionService, new UserAddressMapper(), configuration,
				additionalInfoService);
	}

	@Test
	void resolveAndStrip_keepsOptedOutEmailOutOfEgovUserAndEncryptsAdditionalInfo() throws Exception {
		PetRegistrationApplication application = PetRegistrationApplication.builder().id("PTR-1")
				.tenantId("pg.citya").applicantName("Citizen").mobileNumber("9876543210")
				.emailId("citizen@example.com")
				.alternateMobileNo("9876500000")
				.additionalInfo(Map.of("emailId", "citizen@example.com")).build();
		PetAdditionalContactInfo encryptedEmail = PetAdditionalContactInfo.builder().id("PTR-1")
				.emailId("encrypted-email").build();
		PetAdditionalContactInfo encryptedMobile = PetAdditionalContactInfo.builder().id("PTR-1")
				.alternateMobileNo("encrypted-mobile").build();
		when(encryptionService.encryptJson(any(PetAdditionalContactInfo.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetAdditionalContactInfo.class))).thenReturn(encryptedEmail, encryptedMobile);
		when(resolutionService.resolveOrCreateUserUuid(any(), isNull(), any(User.class), isNull(), eq("pg.citya"),
				eq(true))).thenReturn("user-1");

		PetIdentityService.IdentitySnapshot snapshot = service.resolveAndStrip(requestInfo, application);

		ArgumentCaptor<User> userInput = ArgumentCaptor.forClass(User.class);
		verify(resolutionService).resolveOrCreateUserUuid(eq(requestInfo), isNull(), userInput.capture(), isNull(),
				eq("pg.citya"), eq(true));
		assertThat(userInput.getValue().getEmailId()).isNull();
		assertThat(application.getAdditionalInfo()).containsExactly(Map.entry("emailId", "encrypted-email"));
		assertThat(application.getAlternateMobileNo()).isEqualTo("encrypted-mobile");
		assertThat(snapshot.additionalInfo()).containsExactly(Map.entry("emailId", "citizen@example.com"));
		assertThat(snapshot.alternateMobileNo()).isEqualTo("9876500000");

		service.restoreResponse(application, snapshot);

		assertThat(application.getAlternateMobileNo()).isEqualTo("9876500000");
	}

	@Test
	void decryptAdditionalInfo_decryptsEmailAndSeparateAlternateMobileColumn() throws Exception {
		PetRegistrationApplication application = PetRegistrationApplication.builder().id("PTR-1")
				.additionalInfo(Map.of("emailId", "encrypted-email")).alternateMobileNo("encrypted-mobile").build();
		PetAdditionalContactInfo decryptedEmail = PetAdditionalContactInfo.builder().id("PTR-1")
				.emailId("citizen@example.com").build();
		PetAdditionalContactInfo decryptedMobile = PetAdditionalContactInfo.builder().id("PTR-1")
				.alternateMobileNo("9876500000").build();
		when(encryptionService.decryptJson(any(RequestInfo.class), any(), eq("PTRApplicantContactInfoDecrypDisabled"),
				eq("PTRApplicantContactInfoDecryptionDisabled"), eq(PetAdditionalContactInfo.class)))
				.thenReturn(List.of(decryptedEmail), List.of(decryptedMobile));

		service.decryptAdditionalInfo(List.of(application), requestInfo);

		assertThat(application.getAdditionalInfo()).containsExactly(Map.entry("emailId", "citizen@example.com"));
		assertThat(application.getAlternateMobileNo()).isEqualTo("9876500000");
	}
}
