package org.upyog.family.notification.family;

import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.upyog.family.notification.NotificationPlaceholderKeys;
import org.upyog.family.notification.config.NotificationSettings;
import org.upyog.family.notification.model.NotificationContext;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.web.contract.CitizenProfile;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.Workflow;
import org.upyog.family.notification.model.NotificationRecipientAudience;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FamilyNotificationMapperTest {

    private UserClient userClient;
    private FileStoreClient fileStoreClient;
    private FamilyNotificationMapper mapper;

    @BeforeEach
    void setUp() {
        NotificationSettings settings = new NotificationSettings();
        settings.setBusinessModule("family-service");
        settings.setBusinessService("family-service");
        settings.setEventName("Family");
        settings.setEventPostedBy("SYSTEM-FAMILY");
        settings.setUiHost("https://staging.example.org");
        settings.setViewApplicationLink("upyog-ui/citizen/family/family-summary/$familyId");
        userClient = mock(UserClient.class);
        fileStoreClient = mock(FileStoreClient.class);
        mapper = new FamilyNotificationMapper(settings, userClient, fileStoreClient);
    }

    @Test
    void skipsEventsThatAreNotWorkflowTransitions() {
        FamilyRequest request = FamilyRequest.builder()
                .family(Family.builder().familyId("FAM-1").tenantId("pg.citya").build())
                .build();
        assertTrue(mapper.map(request).isEmpty());
    }

    @Test
    void skipsWhenApplicationStatusIsBlankEvenIfActionIsPresent() {
        Family family = Family.builder()
                .tenantId("pg.citya")
                .familyId("FAM-1")
                .members(List.of(FamilyMember.builder().userUuid("user-1").active(true).mobileNumber("111").build()))
                .workflow(Workflow.builder().action("APPROVE").build())
                .build();
        assertTrue(mapper.map(FamilyRequest.builder()
                .requestInfo(new RequestInfo())
                .family(family)
                .build()).isEmpty());
    }

    @Test
    void mapsApplyTransitionAndEnrichesContactFromUserService() {
        when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(Map.of(
                "user-1", CitizenProfile.builder()
                        .uuid("user-1")
                        .name("Asha")
                        .mobileNumber("9999999999")
                        .emailId("asha@example.com")
                        .build()));

        FamilyMember head = FamilyMember.builder()
                .userUuid("user-1")
                .isHead(true)
                .active(true)
                .mobileNumber("0000000000")
                .name("Spoofed Name")
                .build();
        Family family = Family.builder()
                .tenantId("pg.citya")
                .familyId("FAM-1")
                .applicationNo("FAM-APP-1")
                .applicationStatus("PENDING_FOR_APPROVAL")
                .headUserUuid("user-1")
                .members(List.of(head))
                .workflow(Workflow.builder().action("APPLY").build())
                .build();

        Optional<NotificationContext> context = mapper.map(FamilyRequest.builder()
                .requestInfo(new RequestInfo())
                .family(family)
                .build());

        assertTrue(context.isPresent());
        NotificationContext notification = context.get();
        assertEquals("APPLY", notification.getAction());
        assertEquals("PENDING_FOR_APPROVAL", notification.getApplicationStatus());
        assertEquals("family-service", notification.getModuleCode());
        assertEquals("FAM-APP-1",
                notification.getPlaceholders().get(NotificationPlaceholderKeys.APPLICATION_NUMBER));
        assertEquals("9999999999", notification.getRecipients().get(0).getMobileNumber());
        assertEquals("Asha", notification.getRecipients().get(0).getName());
        assertEquals("asha@example.com", notification.getRecipients().get(0).getEmailId());
        assertEquals("https://staging.example.org/upyog-ui/citizen/family/family-summary/FAM-1",
                notification.getPlaceholders().get(NotificationPlaceholderKeys.PORTAL_LINK));
    }

    @Test
    void portalLinkUsesViewApplicationLinkProperty() {
        when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(Map.of(
                "user-1", CitizenProfile.builder().uuid("user-1").name("Asha").mobileNumber("9999999999").build()));

        NotificationSettings linkSettings = new NotificationSettings();
        linkSettings.setBusinessModule("family-service");
        linkSettings.setBusinessService("family-service");
        linkSettings.setUiHost("https://custom.portal");
        linkSettings.setViewApplicationLink("custom-path/family/$familyId/details");
        FamilyNotificationMapper linkMapper = new FamilyNotificationMapper(linkSettings, userClient, fileStoreClient);

        Family family = Family.builder()
                .tenantId("pg.citya")
                .familyId("FAM-99")
                .applicationNo("APP-99")
                .applicationStatus("APPROVED")
                .headUserUuid("user-1")
                .members(List.of(FamilyMember.builder().userUuid("user-1").isHead(true).active(true).build()))
                .workflow(Workflow.builder().action("APPROVE").build())
                .build();

        String portalLink = linkMapper.map(FamilyRequest.builder()
                        .requestInfo(new RequestInfo())
                        .family(family)
                        .build())
                .orElseThrow()
                .getPlaceholders()
                .get(NotificationPlaceholderKeys.PORTAL_LINK);

        assertEquals("https://custom.portal/custom-path/family/FAM-99/details", portalLink);
    }

    @Test
    void includesWorkflowAssigneesAsEmployees() {
        when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(Map.of(
                "user-1", CitizenProfile.builder().uuid("user-1").name("Asha").mobileNumber("9999999999").build(),
                "emp-1", CitizenProfile.builder().uuid("emp-1").name("Ravi Officer").mobileNumber("8888888888")
                        .emailId("ravi@ulb.gov").build()));

        Family family = Family.builder()
                .tenantId("pg.citya")
                .familyId("FAM-1")
                .applicationNo("FAM-APP-1")
                .applicationStatus("PENDING_FOR_APPROVAL")
                .headUserUuid("user-1")
                .members(List.of(FamilyMember.builder().userUuid("user-1").isHead(true).active(true).build()))
                .workflow(Workflow.builder().action("APPLY").assignes(List.of("emp-1")).build())
                .build();

        var context = mapper.map(FamilyRequest.builder()
                .requestInfo(new RequestInfo())
                .family(family)
                .build()).orElseThrow();

        assertEquals(2, context.getRecipients().size());
        var employee = context.getRecipients().stream()
                .filter(r -> "emp-1".equals(r.getUserUuid()))
                .findFirst()
                .orElseThrow();
        assertEquals(NotificationRecipientAudience.EMPLOYEE, employee.getAudience());
        assertEquals("Ravi Officer", employee.getName());
    }

    @Test
    void approvedTransitionResolvesCertificateUrlFromFilestore() {
        when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(Map.of(
                "user-1", CitizenProfile.builder().uuid("user-1").name("Asha").mobileNumber("9999999999").build()));
        when(fileStoreClient.resolveFileUrl("pg.citya", "fs-cert-1"))
                .thenReturn(Optional.of("https://files.example.org/cert.pdf"));

        Family family = Family.builder()
                .tenantId("pg.citya")
                .familyId("FAM-1")
                .applicationNo("FAM-APP-1")
                .applicationStatus("APPROVED")
                .familyCertificateId("fs-cert-1")
                .headUserUuid("user-1")
                .members(List.of(FamilyMember.builder().userUuid("user-1").isHead(true).active(true).build()))
                .workflow(Workflow.builder().action("APPROVE").build())
                .build();

        String certificateUrl = mapper.map(FamilyRequest.builder()
                        .requestInfo(new RequestInfo())
                        .family(family)
                        .build())
                .orElseThrow()
                .getPlaceholders()
                .get(NotificationPlaceholderKeys.CERTIFICATE_URL);

        assertEquals("https://files.example.org/cert.pdf", certificateUrl);
    }

    @Test
    void nonApprovedTransitionLeavesCertificateUrlEmpty() {
        when(userClient.searchUsersByUuids(anyList(), any())).thenReturn(Map.of(
                "user-1", CitizenProfile.builder().uuid("user-1").name("Asha").mobileNumber("9999999999").build()));

        Family family = Family.builder()
                .tenantId("pg.citya")
                .familyId("FAM-1")
                .applicationNo("FAM-APP-1")
                .applicationStatus("PENDING_FOR_APPROVAL")
                .familyCertificateId("fs-cert-1")
                .headUserUuid("user-1")
                .members(List.of(FamilyMember.builder().userUuid("user-1").isHead(true).active(true).build()))
                .workflow(Workflow.builder().action("APPLY").build())
                .build();

        String certificateUrl = mapper.map(FamilyRequest.builder()
                        .requestInfo(new RequestInfo())
                        .family(family)
                        .build())
                .orElseThrow()
                .getPlaceholders()
                .get(NotificationPlaceholderKeys.CERTIFICATE_URL);

        assertEquals("", certificateUrl);
    }
}