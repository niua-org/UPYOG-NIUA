package org.egov.user.domain.service.utils;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.kafka.CustomKafkaTemplate;
import org.egov.user.config.UserServiceConstants;
import org.egov.user.domain.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationUtilTest {

    @Mock
    private CustomKafkaTemplate<String, Object> kafkaTemplate;
    @Mock
    private LocalizationUtil localizationUtil;

    private NotificationUtil notificationUtil;

    @BeforeEach
    void setUp() {
        notificationUtil = new NotificationUtil();
        ReflectionTestUtils.setField(notificationUtil, "kafkaTemplate", kafkaTemplate);
        ReflectionTestUtils.setField(notificationUtil, "localizationUtil", localizationUtil);
        ReflectionTestUtils.setField(notificationUtil, "emailNotificationTopic", "egov.email.topic");
        ReflectionTestUtils.setField(notificationUtil, "smsNotificationTopic", "egov.sms.topic");
    }

    @Test
    void sendEmail_emailChanged_publishesEmailAndSms() {
        RequestInfo requestInfo = RequestInfo.builder().build();
        User existing = User.builder()
                .emailId("old@example.com")
                .mobileNumber("9876543210")
                .locale("en")
                .build();
        User updated = User.builder().emailId("new@example.com").build();
        when(localizationUtil.getLocalizedMessage(
                eq(UserServiceConstants.EMAIL_UPDATION_CODE), eq("en"), eq(requestInfo)))
                .thenReturn("Email changed from {oldEmail} to {newEmail}");

        notificationUtil.sendEmail(requestInfo, existing, updated);

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(kafkaTemplate).send(eq("egov.email.topic"), payloadCaptor.capture());
        verify(kafkaTemplate).send(eq("egov.sms.topic"), payloadCaptor.capture());
        assertThat(payloadCaptor.getAllValues()).hasSize(2);
    }
}