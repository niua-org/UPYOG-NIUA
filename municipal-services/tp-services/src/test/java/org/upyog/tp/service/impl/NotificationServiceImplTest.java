package org.upyog.tp.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.junit.jupiter.api.Test;
import org.upyog.tp.config.TreePruningConfiguration;
import org.upyog.tp.repository.ServiceRequestRepository;
import org.upyog.tp.service.UserAddressMapper;
import org.upyog.tp.service.UserIdentityResolutionService;
import org.upyog.tp.util.NotificationUtil;
import org.upyog.tp.web.models.events.EventRequest;
import org.upyog.tp.web.models.treePruning.TreePruningBookingDetail;
import org.upyog.tp.web.models.treePruning.TreePruningBookingRequest;
import org.upyog.tp.web.models.user.User;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class NotificationServiceImplTest {

    @Test
    void process_resolvesApplicantDetailFromApplicantUuidWhenStrippedFromKafka() {
        TreePruningConfiguration config = new TreePruningConfiguration();
        config.setModuleName("request-service");
        config.setIsSMSNotificationEnabled(false);
        config.setIsEmailNotificationEnabled(false);

        NotificationUtil util = new NotificationUtil(null, config, null, null) {
            @Override
            public String getLocalizationMessages(String tenantId, RequestInfo requestInfo) {
                return "{}";
            }

            @Override
            public Map<String, String> getCustomizedMsg(RequestInfo requestInfo,
                                                      TreePruningBookingDetail detail,
                                                      String localizationMessage) {
                assertNotNull(detail.getApplicantDetail());
                assertEquals("Arjun Kapoor", detail.getApplicantDetail().getName());
                assertEquals("9999999999", detail.getApplicantDetail().getMobileNumber());
                return Collections.singletonMap(MESSAGE_TEXT, "Booked by " + detail.getApplicantDetail().getName());
            }

            @Override
            public Map<String, String> fetchUserUUIDs(String mobileNumber, RequestInfo requestInfo, String tenantId) {
                return Collections.singletonMap(mobileNumber, "u-1");
            }

            @Override
            public Map<String, String> fetchUserUUIDs(java.util.Set<String> mobileNumbers,
                                                      RequestInfo requestInfo,
                                                      String tenantId) {
                return Collections.emptyMap();
            }

            @Override
            public List<String> fetchChannelList(RequestInfo requestInfo, String tenantId, String moduleName, String action) {
                return Collections.emptyList();
            }

            @Override
            public void sendEventNotification(EventRequest request) {
            }
        };

        UserIdentityResolutionService resolutionService = new UserIdentityResolutionService(
                config, new ServiceRequestRepository(new ObjectMapper(), null), new UserAddressMapper(), new ObjectMapper()) {
            @Override
            public Map<String, User> fetchUsersMap(RequestInfo requestInfo, Collection<String> uuids) {
                User user = new User();
                user.setUuid("u-1");
                user.setName("Arjun Kapoor");
                user.setMobileNumber("9999999999");
                user.setEmailId("arjun@example.com");
                return Collections.singletonMap("u-1", user);
            }
        };

        NotificationServiceImpl service = new NotificationServiceImpl(config, util, resolutionService);
        TreePruningBookingRequest kafkaRequest = TreePruningBookingRequest.builder()
                .requestInfo(new RequestInfo())
                .treePruningBookingDetail(TreePruningBookingDetail.builder()
                        .bookingId("bk-1")
                        .bookingNo("TP-1")
                        .tenantId("pg.citya")
                        .applicantUuid("u-1")
                        .build())
                .build();

        service.process(kafkaRequest, "BOOKING_CREATED");

        assertNotNull(kafkaRequest.getTreePruningBookingDetail().getApplicantDetail());
        assertEquals("Arjun Kapoor", kafkaRequest.getTreePruningBookingDetail().getApplicantDetail().getName());
        assertEquals("9999999999", kafkaRequest.getTreePruningBookingDetail().getApplicantDetail().getMobileNumber());
    }
}
