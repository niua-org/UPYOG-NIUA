package org.upyog.sv.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.upyog.sv.config.StreetVendingConfiguration;
import org.upyog.sv.constants.StreetVendingConstants;
import org.upyog.sv.repository.StreetVendingRepository;
import org.upyog.sv.service.DemandService;
import org.upyog.sv.service.EnrichmentService;
import org.upyog.sv.service.MdmsCacheService;
import org.upyog.sv.service.StreetVendingEncryptionService;
import org.upyog.sv.service.WorkflowService;
import org.upyog.sv.user.mapper.UserAddressMapper;
import digit.models.coremodels.user.AddressV2;
import org.upyog.sv.user.service.UserIdentityResolutionService;
import org.upyog.sv.util.MdmsUtil;
import org.upyog.sv.validator.StreetVendingValidator;
import org.upyog.sv.web.models.StreetVendingDetail;
import org.upyog.sv.web.models.StreetVendingRequest;
import org.upyog.sv.web.models.StreetVendingSearchCriteria;
import org.upyog.sv.web.models.VendorDetail;
import org.upyog.sv.web.models.Workflow;
import org.upyog.sv.web.models.common.AuditDetails;
import org.upyog.sv.web.models.workflow.State;

/**
 * Security unit tests for {@link StreetVendingServiceImpl} covering citizen scoping,
 * on-behalf role enforcement, and update ownership/identity protection.
 */
@ExtendWith(MockitoExtension.class)
class StreetVendingServiceImplSecurityTest {

	@Mock
	private MdmsUtil util;
	@Mock
	private EnrichmentService enrichmentService;
	@Mock
	private StreetVendingRepository streetVendingRepository;
	@Mock
	private DemandService demandService;
	@Mock
	private WorkflowService workflowService;
	@Mock
	private StreetVendingValidator validator;
	@Mock
	private StreetVendingEncryptionService encryptionService;
	@Mock
	private MdmsCacheService mdmsCache;
	@Mock
	private UserIdentityResolutionService userIdentityResolutionService;
	@Mock
	private UserAddressMapper userAddressMapper;
	@Mock
	private StreetVendingConfiguration config;

	private StreetVendingServiceImpl service;

	@BeforeEach
	void setUp() {
		when(config.getOnBehalfRoles()).thenReturn("SVCEMP");
		service = new StreetVendingServiceImpl(
				util, enrichmentService, streetVendingRepository, demandService,
				workflowService, validator, encryptionService, mdmsCache,
				userIdentityResolutionService, userAddressMapper, config);
	}

	/** Verifies that citizen callers are scoped to their own UUID in summary search. */
	@Test
	void getStreetVendingSummaryDetails_citizenCaller_scopesToCallerUuid() {
		RequestInfo requestInfo = RequestInfo.builder()
				.userInfo(User.builder()
						.uuid("citizen-uuid-1")
						.roles(List.of(Role.builder().code(StreetVendingConstants.CITIZEN).build()))
						.build())
				.build();
		StreetVendingSearchCriteria criteria = new StreetVendingSearchCriteria();
		when(streetVendingRepository.getStreetVendingApplications(any())).thenReturn(Collections.emptyList());

		service.getStreetVendingSummaryDetails(requestInfo, criteria);

		assertEquals(List.of("citizen-uuid-1"), criteria.getCreatedBy());
	}

	/** Verifies that an employee without an authorized on-behalf role is rejected on create. */
	@Test
	void createStreetVendingApplication_employeeWithoutOnBehalfRole_throwsUnauthorized() {
		RequestInfo requestInfo = RequestInfo.builder()
				.userInfo(User.builder()
						.uuid("emp-uuid-1")
						.roles(List.of(Role.builder().code("EMPLOYEE").build()))
						.build())
				.build();
		StreetVendingRequest request = StreetVendingRequest.builder()
				.requestInfo(requestInfo)
				.streetVendingDetail(StreetVendingDetail.builder()
						.tenantId("pg.citya")
						.vendorUuid("citizen-uuid-1")
						.build())
				.build();

		CustomException ex = assertThrows(CustomException.class,
				() -> service.createStreetVendingApplication(request));
		assertEquals(StreetVendingConstants.UNAUTHORIZED_ROLE, ex.getCode());
	}

	/** Verifies that update preserves existing vendorUuid/addressIds and resets dependent vendorId. */
	@Test
	void updateStreetVendingApplication_preservesExistingIdentityAndAddressIds() {
		RequestInfo requestInfo = RequestInfo.builder()
				.userInfo(User.builder()
						.uuid("emp-uuid-1")
						.roles(List.of(Role.builder().code("SVCEMP").build()))
						.build())
				.build();
		StreetVendingDetail existing = StreetVendingDetail.builder()
				.applicationNo("SV-1")
				.vendorUuid("owner-uuid")
				.permanentAddressId(10L)
				.correspondenceAddressId(20L)
				.auditDetails(AuditDetails.builder().createdBy("owner-uuid").build())
				.build();
		VendorDetail dependent = VendorDetail.builder().vendorId("attacker-uuid").build();
		StreetVendingDetail incoming = StreetVendingDetail.builder()
				.applicationNo("SV-1")
				.vendorUuid("attacker-uuid")
				.permanentAddressId(999L)
				.correspondenceAddressId(888L)
				.vendorDetail(List.of(dependent))
				.workflow(Workflow.builder().action("VERIFY").build())
				.build();
		StreetVendingRequest request = StreetVendingRequest.builder()
				.requestInfo(requestInfo)
				.streetVendingDetail(incoming)
				.build();

		when(validator.validateApplicationExistence(any())).thenReturn(existing);
		when(workflowService.updateWorkflowStatus(any()))
				.thenReturn(State.builder().applicationStatus("PENDING_VERIFICATION").build());
		when(encryptionService.encryptObject(any())).thenReturn(incoming);
		when(streetVendingRepository.isSchedulePaymentPending(any(), any())).thenReturn(true);

		service.updateStreetVendingApplication(request);

		assertEquals("owner-uuid", incoming.getVendorUuid());
		assertEquals(10L, incoming.getPermanentAddressId());
		assertEquals(20L, incoming.getCorrespondenceAddressId());
		assertEquals("owner-uuid", dependent.getVendorId());
	}

	/** Verifies that supplying an address ID owned by another user throws {@code ADDRESS_OWNERSHIP_FAILED}. */
	@Test
	void createStreetVendingApplication_addressOwnedByDifferentUser_throwsOwnershipFailed() {
		RequestInfo requestInfo = RequestInfo.builder()
				.userInfo(User.builder()
						.uuid("citizen-uuid-1")
						.roles(List.of(Role.builder().code(StreetVendingConstants.CITIZEN).build()))
						.build())
				.build();
		StreetVendingRequest request = StreetVendingRequest.builder()
				.requestInfo(requestInfo)
				.streetVendingDetail(StreetVendingDetail.builder()
						.tenantId("pg.citya")
						.permanentAddressId(10L)
						.correspondenceAddressId(10L)
						.build())
				.build();

		when(userIdentityResolutionService.fetchAddressesByIds(any(), any(), any()))
				.thenReturn(Map.of(10L, AddressV2.builder().id(10L).uuid("other-user-uuid").build()));

		CustomException ex = assertThrows(CustomException.class,
				() -> service.createStreetVendingApplication(request));
		assertEquals(StreetVendingConstants.ADDRESS_OWNERSHIP_FAILED, ex.getCode());
	}

	/** Verifies that workflow employees (TVCEMPLOYEE, INSPECTIONOFFICER) can transition applications via _update. */
	@Test
	void updateStreetVendingApplication_workflowEmployees_allowed() {
		for (String roleCode : List.of("TVCEMPLOYEE", "INSPECTIONOFFICER")) {
			String action = "TVCEMPLOYEE".equals(roleCode) ? "APPROVE" : "FORWARD";
			RequestInfo requestInfo = RequestInfo.builder()
					.userInfo(User.builder()
							.uuid("wf-emp-uuid")
							.roles(List.of(Role.builder().code(roleCode).build()))
							.build())
					.build();
			StreetVendingDetail existing = StreetVendingDetail.builder()
					.applicationNo("SV-1")
					.vendorUuid("owner-uuid")
					.permanentAddressId(10L)
					.correspondenceAddressId(20L)
					.build();
			StreetVendingDetail incoming = StreetVendingDetail.builder()
					.applicationNo("SV-1")
					.workflow(Workflow.builder().action(action).build())
					.build();
			StreetVendingRequest request = StreetVendingRequest.builder()
					.requestInfo(requestInfo)
					.streetVendingDetail(incoming)
					.build();

			when(validator.validateApplicationExistence(any())).thenReturn(existing);
			when(workflowService.updateWorkflowStatus(any()))
					.thenReturn(State.builder().applicationStatus("APPROVED").build());
			when(encryptionService.encryptObject(any())).thenReturn(incoming);
			when(streetVendingRepository.isSchedulePaymentPending(any(), any())).thenReturn(true);

			service.updateStreetVendingApplication(request);
			assertEquals("owner-uuid", incoming.getVendorUuid());
		}
	}
}
