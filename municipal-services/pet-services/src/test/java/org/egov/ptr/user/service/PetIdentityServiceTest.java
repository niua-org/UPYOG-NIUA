package org.egov.ptr.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.ptr.config.PetConfiguration;
import org.egov.ptr.models.Address;
import org.egov.ptr.models.AuditDetails;
import org.egov.ptr.models.Document;
import org.egov.ptr.models.PetApplicationSearchCriteria;
import org.egov.ptr.models.PetDetails;
import org.egov.ptr.models.PetRegistrationApplication;
import org.egov.ptr.user.mapper.UserAddressMapper;
import org.egov.ptr.user.model.AddressV2;
import org.egov.ptr.user.model.CitizenUser;
import org.egov.ptr.user.service.PetIdentityService.IdentitySnapshot;
import org.egov.ptr.util.PTRConstants;
import org.egov.tracer.model.CustomException;
import org.egov.encryption.EncryptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for write-side stripping and read-side enrichment of pet applications.
 */
@ExtendWith(MockitoExtension.class)
class PetIdentityServiceTest {

	@Mock
	private UserIdentityResolutionService resolutionService;

	@Mock
	private EncryptionService encryptionService;

	private PetIdentityService service;
	private final RequestInfo requestInfo = RequestInfo.builder().build();

	@BeforeEach
	void setUp() throws Exception {
		PetConfiguration config = PetConfiguration.builder().addressAutoCreate(true).build();
		lenient().when(encryptionService.encryptJson(any(PetRegistrationApplication.class), eq("PTRApplicantContactInfo"),
				eq("pg"), eq(PetRegistrationApplication.class)))
				.thenReturn(PetRegistrationApplication.builder().id("p-1").emailId("encrypted-email").build());
		PetAdditionalInfoEncryptionService additionalInfoEncryptionService =
				new PetAdditionalInfoEncryptionService(encryptionService, "pg", false);
		service = new PetIdentityService(resolutionService, new UserAddressMapper(), config,
				additionalInfoEncryptionService);
	}

	private PetRegistrationApplication application() {
		Address address = Address.builder().id("a-1").tenantId("pg.citya").registrationId("p-1")
				.doorNo("12").addressLine1("Main road").city("Amritsar")
				.pincode("143001").latitude(31.6).longitude(74.8).build();
		return PetRegistrationApplication.builder().id("p-1").tenantId("pg.citya").applicationNumber("PT-1")
				.applicantName("Alice").mobileNumber("9876543210").emailId("a@b.c").fatherName("Bob")
				.dob("1990-01-02").address(address).build();
	}

	/** Identity data, including DOB, is not persisted; the response restores only the approved identity fields. */
	@Test
	void resolveAndStrip_clearsCopiesAndRestoresResponse() {
		PetRegistrationApplication app = application();
		app.getAddress().setHouseNo("45");
		when(resolutionService.resolveUserUuid(any(), any(), any(), eq("pg.citya")))
				.thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(any(), any(), eq("user-1"), any(), eq("pg.citya"), eq(true)))
				.thenReturn(501L);

		IdentitySnapshot snapshot = service.resolveAndStrip(requestInfo, app);

		assertThat(app.getUserUuid()).isEqualTo("user-1");
		assertThat(app.getAddressId()).isEqualTo(501L);
		assertThat(app.getApplicantName()).isNull();
		assertThat(app.getMobileNumber()).isNull();
		assertThat(app.getEmailId()).isNull();
		assertThat(app.getDob()).isNull();
		assertThat(app.getFatherName()).isEqualTo("Bob");
		assertThat(app.getAddress().getId()).isEqualTo("a-1");
		assertThat(app.getAddress().getTenantId()).isEqualTo("pg.citya");
		assertThat(app.getAddress().getRegistrationId()).isEqualTo("p-1");
		assertThat(app.getAddress().getDoorNo()).isEqualTo("12");
		assertThat(app.getAddress().getLatitude()).isEqualTo(31.6);
		assertThat(app.getAddress().getLongitude()).isEqualTo(74.8);
		assertThat(app.getAddress().getHouseNo()).isNull();
		assertThat(app.getAddress().getAddressLine1()).isNull();
		assertThat(app.getAddress().getCity()).isNull();
		assertThat(app.getAddress().getPincode()).isNull();

		service.restoreResponse(app, snapshot);

		assertThat(app.getApplicantName()).isEqualTo("Alice");
		assertThat(app.getMobileNumber()).isEqualTo("9876543210");
		assertThat(app.getEmailId()).isEqualTo("a@b.c");
		assertThat(app.getAddress().getAddressLine1()).isEqualTo("Main road");
		assertThat(app.getAddress().getDoorNo()).isEqualTo("12");
		assertThat(app.getAddress().getHouseNo()).isEqualTo("45");
		assertThat(app.getUserUuid()).isEqualTo("user-1");
		assertThat(app.getDob()).isNull();
	}

	/** doorNo is never part of the address sent to egov-user. */
	@Test
	void resolveAndStrip_doesNotSendDoorNo() {
		PetRegistrationApplication app = application();
		when(resolutionService.resolveUserUuid(any(), any(), any(), any()))
				.thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(any(), any(), any(), any(), any(), anyBoolean()))
				.thenReturn(501L);

		service.resolveAndStrip(requestInfo, app);

		org.mockito.ArgumentCaptor<AddressV2> captor = org.mockito.ArgumentCaptor.forClass(AddressV2.class);
		verify(resolutionService).resolveOrCreateAddressId(any(), any(), any(), captor.capture(), any(), anyBoolean());
		assertThat(captor.getValue().toString()).doesNotContain("12");
	}

	/** An identity conflict stops the write; nothing is cleared. */
	@Test
	void resolveAndStrip_nameMismatch_propagatesAndKeepsApplication() {
		PetRegistrationApplication app = application();
		when(resolutionService.resolveUserUuid(any(), any(), any(), any()))
				.thenThrow(new CustomException(PTRConstants.USER_IDENTITY_CONFLICT, "conflict"));

		assertThatThrownBy(() -> service.resolveAndStrip(requestInfo, app)).isInstanceOf(CustomException.class);
		assertThat(app.getApplicantName()).isEqualTo("Alice");
	}

	/** Address failures after a personal address was submitted fail the write like CHB/ADV. */
	@Test
	void resolveAndStrip_addressCreateFails_throws() {
		PetRegistrationApplication app = application();
		when(resolutionService.resolveUserUuid(any(), any(), any(), any()))
				.thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(any(), any(), any(), any(), any(), anyBoolean()))
				.thenThrow(new CustomException(PTRConstants.ADDRESS_CREATE_FAILED, "failed"));

		assertThatThrownBy(() -> service.resolveAndStrip(requestInfo, app))
				.isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode())
				.isEqualTo(PTRConstants.ADDRESS_CREATE_FAILED);
		assertThat(app.getApplicantName()).isEqualTo("Alice");
		assertThat(app.getAddress().getAddressLine1()).isEqualTo("Main road");
	}

	/** {@code addressId} alone is allowed; no module address row is required before identity resolution. */
	@Test
	void resolveAndStrip_addressIdOnly_clearsModuleAddressAfterLink() {
		PetRegistrationApplication app = application();
		app.setAddress(null);
		app.setAddressId(501L);
		when(resolutionService.resolveUserUuid(any(), any(), any(), any()))
				.thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(any(), eq(501L), eq("user-1"), any(), eq("pg.citya"),
				anyBoolean())).thenReturn(501L);

		service.resolveAndStrip(requestInfo, app);

		assertThat(app.getAddressId()).isEqualTo(501L);
		assertThat(app.getAddress()).isNull();
	}

	@Test
	void resolveAndStrip_existingUuidAndAddressWithoutPersonalFields() {
		PetRegistrationApplication app = PetRegistrationApplication.builder().tenantId("pg.citya")
				.userUuid("user-1").addressId(501L).build();
		when(resolutionService.resolveUserUuid(eq(requestInfo), eq("user-1"), any(), eq("pg.citya"))).thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(eq(requestInfo), eq(501L), eq("user-1"), any(),
				eq("pg.citya"), eq(true))).thenReturn(501L);

		service.resolveAndStrip(requestInfo, app);

		assertThat(app.getUserUuid()).isEqualTo("user-1");
		assertThat(app.getAddressId()).isEqualTo(501L);
	}

	/** No personal address and no addressId skips egov-user address resolution without error. */
	@Test
	void resolveAndStrip_noAddress_skipsAddressResolution() {
		PetRegistrationApplication app = application();
		app.setAddress(null);
		when(resolutionService.resolveUserUuid(any(), any(), any(), any()))
				.thenReturn("user-1");

		service.resolveAndStrip(requestInfo, app);

		assertThat(app.getAddressId()).isNull();
		assertThat(app.getAddress()).isNull();
		verify(resolutionService, never()).resolveOrCreateAddressId(any(), any(), any(), any(), any(), anyBoolean());
	}

	/** An address id that does not belong to the user is never swallowed. */
	@Test
	void resolveAndStrip_invalidAddressId_throws() {
		PetRegistrationApplication app = application();
		app.setAddressId(99L);
		when(resolutionService.resolveUserUuid(any(), any(), any(), any()))
				.thenReturn("user-1");
		when(resolutionService.resolveOrCreateAddressId(any(), any(), any(), any(), any(), anyBoolean()))
				.thenThrow(new CustomException(PTRConstants.INVALID_ADDRESS_ID, "bad"));

		assertThatThrownBy(() -> service.resolveAndStrip(requestInfo, app)).isInstanceOf(CustomException.class)
				.extracting(ex -> ((CustomException) ex).getCode()).isEqualTo(PTRConstants.INVALID_ADDRESS_ID);
	}

	/** When egov-user has no record for the uuid, legacy columns stay as they are. */
	@Test
	void enrich_userMissing_keepsLegacyColumns() {
		PetRegistrationApplication app = application();
		app.setUserUuid("user-1");
		when(resolutionService.fetchUsersMap(any(), anyCollection())).thenReturn(Map.of());

		service.enrich(List.of(app), requestInfo, true);

		assertThat(app.getApplicantName()).isEqualTo("Alice");
		assertThat(app.getMobileNumber()).isEqualTo("9876543210");
	}

	/** An egov-user failure does not break the search. */
	@Test
	void enrich_failure_isSwallowed() {
		PetRegistrationApplication app = application();
		app.setUserUuid("user-1");
		when(resolutionService.fetchUsersMap(any(), anyCollection())).thenThrow(new RuntimeException("down"));

		service.enrich(List.of(app), requestInfo, false);

		assertThat(app.getApplicantName()).isEqualTo("Alice");
	}

	/** Summary enrichment loads users once and never calls the address API. */
	@Test
	void enrich_summaryOnly_skipsAddressLookup() {
		PetRegistrationApplication first = application();
		first.setUserUuid("user-1");
		first.setApplicantName(null);
		PetRegistrationApplication second = application();
		second.setUserUuid("user-1");
		when(resolutionService.fetchUsersMap(any(), anyCollection()))
				.thenReturn(Map.of("user-1", CitizenUser.builder().uuid("user-1").name("Alice U").build()));

		service.enrich(List.of(first, second), requestInfo, true);

		assertThat(first.getApplicantName()).isEqualTo("Alice U");
		verify(resolutionService, times(1)).fetchUsersMap(any(), anyCollection());
		verify(resolutionService, never()).fetchAddressesMap(any(), anyList());
	}

	/** Detail enrichment overlays the egov-user address and keeps the module door number. */
	@Test
	void enrich_detail_overlaysAddressAndKeepsDoorNo() {
		PetRegistrationApplication app = PetRegistrationApplication.builder().userUuid("user-1").addressId(501L)
				.address(Address.builder().doorNo("12").latitude(31.6).longitude(74.8).build()).build();
		when(resolutionService.fetchUsersMap(any(), anyCollection()))
				.thenReturn(Map.of("user-1", CitizenUser.builder().uuid("user-1").name("Alice").build()));
		when(resolutionService.fetchAddressesMap(any(), anyList())).thenReturn(
				Map.of(501L, AddressV2.builder().id(501L).address("Main road").city("Amritsar").build()));

		service.enrich(List.of(app), requestInfo, false);

		assertThat(app.getAddress().getAddressLine1()).isEqualTo("Main road");
		assertThat(app.getAddress().getDoorNo()).isEqualTo("12");
		assertThat(app.getAddress().getLatitude()).isEqualTo(31.6);
		assertThat(app.getAddress().getLongitude()).isEqualTo(74.8);
	}

	/** A summary keeps only list-page fields. */
	@Test
	void toSummary_stripsContactAddressDocumentsAndClinicData() {
		PetRegistrationApplication app = application();
		app.setDocuments(List.of(Document.builder().id("d-1").build()));
		app.setAuditDetails(AuditDetails.builder().createdTime(5L).build());
		app.setPetDetails(PetDetails.builder().id("pt").petName("Rex").petType("Dog").breedType("Lab")
				.clinicName("Clinic").doctorName("Dr").build());
		app.setStatus("APPLIED");

		PetRegistrationApplication summary = service.toSummary(app);

		assertThat(summary.getApplicantName()).isEqualTo("Alice");
		assertThat(summary.getApplicationNumber()).isEqualTo("PT-1");
		assertThat(summary.getStatus()).isEqualTo("APPLIED");
		assertThat(summary.getAuditDetails().getCreatedTime()).isEqualTo(5L);
		assertThat(summary.getPetDetails().getPetName()).isEqualTo("Rex");
		assertThat(summary.getPetDetails().getClinicName()).isNull();
		assertThat(summary.getMobileNumber()).isNull();
		assertThat(summary.getEmailId()).isNull();
		assertThat(summary.getFatherName()).isNull();
		assertThat(summary.getAddress()).isNull();
		assertThat(summary.getDocuments()).isNull();
	}

	/** A client-supplied userUuids filter is discarded; only the resolved ones are used. */
	@Test
	void applyMobileUserFilter_resetsClientSuppliedUuids() {
		PetApplicationSearchCriteria criteria = PetApplicationSearchCriteria.builder().mobileNumber("9876543210")
				.tenantId("pg.citya").userUuids(List.of("forged")).build();
		when(resolutionService.searchUserUuids(any(), any(), any())).thenReturn(List.of("user-1"));

		service.applyMobileUserFilter(criteria, requestInfo);

		assertThat(criteria.getUserUuids()).containsExactly("user-1");
	}
}
