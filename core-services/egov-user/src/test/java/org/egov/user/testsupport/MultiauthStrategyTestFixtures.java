package org.egov.user.testsupport;

import org.egov.user.config.UserConfiguration;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.UserType;

/** Shared fixtures for multiauth strategy unit tests (reduces duplicated setup). */
public final class MultiauthStrategyTestFixtures {

    private MultiauthStrategyTestFixtures() {
    }

    public static UserConfiguration fixedOtpConfiguration() {
        UserConfiguration config = new UserConfiguration();
        config.setCitizenLoginPasswordOtpFixedEnabled(true);
        config.setCitizenLoginPasswordOtpFixedValue("123456");
        config.setRolesStateLevelEnabled(true);
        return config;
    }

    public static UserConfiguration mobileOtpConfiguration() {
        UserConfiguration config = new UserConfiguration();
        config.setCitizenLoginPasswordOtpFixedEnabled(false);
        config.setRolesStateLevelEnabled(true);
        config.setOtpMaxInvalidAttempts(3);
        return config;
    }

    public static UserConfiguration mobileOtpWithMultiAccountSelectionConfiguration() {
        UserConfiguration config = mobileOtpConfiguration();
        config.setCitizenMultiAccountSelectionEnabled(true);
        return config;
    }

    public static User citizenUser(Long id, String uuid, String username, String mobile, String name) {
        return citizenUser(id, uuid, username, mobile, name, null, true);
    }

    public static User citizenUser(
            Long id, String uuid, String username, String mobile, String name, String aadhaarNumber) {
        return citizenUser(id, uuid, username, mobile, name, aadhaarNumber, true);
    }

    public static User citizenUser(
            Long id, String uuid, String username, String mobile, String name, boolean active) {
        return citizenUser(id, uuid, username, mobile, name, null, active);
    }

    public static User citizenUser(
            Long id,
            String uuid,
            String username,
            String mobile,
            String name,
            String aadhaarNumber,
            boolean active) {
        User.UserBuilder builder = User.builder()
                .id(id)
                .uuid(uuid)
                .username(username)
                .mobileNumber(mobile)
                .name(name)
                .gender(Gender.MALE)
                .dob(FixedTestTime.asDate())
                .type(UserType.CITIZEN)
                .tenantId("pg")
                .active(active);
        if (aadhaarNumber != null) {
            builder.aadhaarNumber(aadhaarNumber);
        }
        return builder.build();
    }
}