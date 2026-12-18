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
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.user.mapper.UserAddressMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;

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
				.dob("1990-01-02")
				.alternateMobileNo("9876500000")
				.additionalInfo(Map.of("emailId", "citizen@example.com")).build();
		PetRegistrationApplication encryptedEmail = PetRegistrationApplication.builder().id("PTR-1")
				.emailId("encrypted-email").build();
		PetRegistrationApplication encryptedMobile = PetRegistrationApplication.builder().id("PTR-1")
				.alternateMobileNo("encrypted-mobile").build();
		when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class))).thenReturn(encryptedEmail, encryptedMobile);
		when(resolutionService.resolveOrCreateUserUuid(any(), isNull(), any(User.class), isNull(), eq("pg.citya"),
				eq(true), eq("1990-01-02"))).thenReturn("user-1");

		PetIdentityService.IdentitySnapshot snapshot = service.resolveAndStrip(requestInfo, application);

		ArgumentCaptor<User> userInput = ArgumentCaptor.forClass(User.class);
		ArgumentCaptor<String> applicantDob = ArgumentCaptor.forClass(String.class);
		verify(resolutionService).resolveOrCreateUserUuid(eq(requestInfo), isNull(), userInput.capture(), isNull(),
				eq("pg.citya"), eq(true), applicantDob.capture());
		assertThat(userInput.getValue().getEmailId()).isNull();
		assertThat(applicantDob.getValue()).isEqualTo("1990-01-02");
		assertThat(application.getDob()).isNull();
		assertThat(application.getAdditionalInfo()).containsExactly(Map.entry("emailId", "encrypted-email"));
		assertThat(application.getAlternateMobileNo()).isEqualTo("encrypted-mobile");
		assertThat(snapshot.additionalInfo()).containsExactly(Map.entry("emailId", "citizen@example.com"));
		assertThat(snapshot.alternateMobileNo()).isEqualTo("9876500000");

		service.restoreResponse(application, snapshot);

		assertThat(application.getAdditionalInfo()).isNull();
		assertThat(application.getEmailId()).isEqualTo("citizen@example.com");
		assertThat(application.getAlternateMobileNo()).isEqualTo("9876500000");
	}

	@Test
	void resolveAndStrip_acceptsCurrentUiContactFieldsAndEncryptsThem() throws Exception {
		PetRegistrationApplication application = new ObjectMapper().readValue("""
				{"id":"PTR-1","tenantId":"pg.citya","applicantName":"Citizen",
				 "mobileNumber":"9876543210","emailId":"citizen@example.com","dob":"1990-01-02",
				 "alternateNumber":"9876500000"}
				""", PetRegistrationApplication.class);
		PetRegistrationApplication encryptedEmail = PetRegistrationApplication.builder().id("PTR-1")
				.emailId("encrypted-email").build();
		PetRegistrationApplication encryptedMobile = PetRegistrationApplication.builder().id("PTR-1")
				.alternateMobileNo("encrypted-mobile").build();
		when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class))).thenReturn(encryptedEmail, encryptedMobile);
		when(resolutionService.resolveOrCreateUserUuid(any(), isNull(), any(User.class), isNull(), eq("pg.citya"),
				eq(true), eq("1990-01-02"))).thenReturn("user-1");

		PetIdentityService.IdentitySnapshot snapshot = service.resolveAndStrip(requestInfo, application);

		ArgumentCaptor<User> userInput = ArgumentCaptor.forClass(User.class);
		ArgumentCaptor<String> applicantDob = ArgumentCaptor.forClass(String.class);
		verify(resolutionService).resolveOrCreateUserUuid(eq(requestInfo), isNull(), userInput.capture(), isNull(),
				eq("pg.citya"), eq(true), applicantDob.capture());
		assertThat(userInput.getValue().getEmailId()).isEqualTo("citizen@example.com");
		assertThat(applicantDob.getValue()).isEqualTo("1990-01-02");
		assertThat(application.getDob()).isNull();
		assertThat(application.getAdditionalInfo()).containsExactly(Map.entry("emailId", "encrypted-email"));
		assertThat(application.getAlternateMobileNo()).isEqualTo("encrypted-mobile");
		service.restoreResponse(application, snapshot);
		assertThat(application.getEmailId()).isEqualTo("citizen@example.com");
		assertThat(application.getAlternateMobileNo()).isEqualTo("9876500000");
	}

	@Test
	void resolveAndStrip_existingUuidEncryptsSubmittedContacts() throws Exception {
		PetRegistrationApplication application = PetRegistrationApplication.builder().id("PTR-2")
				.tenantId("pg.citya").userUuid("user-1").addressId(501L)
				.emailId("citizen@example.com").alternateMobileNo("9876500000").build();
		when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class)))
				.thenReturn(PetRegistrationApplication.builder().id("PTR-2").emailId("encrypted-email").build(),
						PetRegistrationApplication.builder().id("PTR-2").alternateMobileNo("encrypted-mobile").build());
		when(resolutionService.resolveOrCreateUserUuid(eq(requestInfo), eq("user-1"), any(User.class), isNull(),
				eq("pg.citya"), eq(true), isNull())).thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(eq(requestInfo), eq(501L), eq("user-1"), isNull(),
				eq("pg.citya"), eq(true))).thenReturn(501L);

		PetIdentityService.IdentitySnapshot snapshot = service.resolveAndStrip(requestInfo, application);

		assertThat(application.getAdditionalInfo()).containsExactly(Map.entry("emailId", "encrypted-email"));
		assertThat(application.getAlternateMobileNo()).isEqualTo("encrypted-mobile");
		assertThat(application.getEmailId()).isNull();
		service.restoreResponse(application, snapshot);
		assertThat(application.getEmailId()).isEqualTo("citizen@example.com");
		assertThat(application.getAlternateMobileNo()).isEqualTo("9876500000");
	}

	@Test
	void decryptAdditionalInfo_decryptsEmailAndSeparateAlternateMobileColumn() throws Exception {
		PetRegistrationApplication application = PetRegistrationApplication.builder().id("PTR-1")
				.additionalInfo(Map.of("emailId", "encrypted-email")).alternateMobileNo("encrypted-mobile").build();
		PetRegistrationApplication decryptedEmail = PetRegistrationApplication.builder().id("PTR-1")
				.emailId("citizen@example.com").build();
		PetRegistrationApplication decryptedMobile = PetRegistrationApplication.builder().id("PTR-1")
				.alternateMobileNo("9876500000").build();
		when(encryptionService.decryptJson(any(RequestInfo.class), any(), eq("PTRApplicantContactInfoDecrypDisabled"),
				eq("PTRApplicantContactInfoDecryptionDisabled"), eq(PetRegistrationApplication.class)))
				.thenReturn(List.of(decryptedEmail), List.of(decryptedMobile));

		service.decryptAdditionalInfo(List.of(application), requestInfo);

		assertThat(application.getAdditionalInfo()).isNull();
		assertThat(application.getEmailId()).isEqualTo("citizen@example.com");
		assertThat(application.getAlternateMobileNo()).isEqualTo("9876500000");
	}
}
