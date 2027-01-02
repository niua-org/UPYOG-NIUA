package org.egov.user.persistence.repository;

import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.testsupport.FixedTestTime;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserUpdateInputsBuilderTest {

    private User oldUser() {
        return User.builder()
                .id(1L)
                .uuid("old-uuid")
                .username("olduser")
                .tenantId("pb")
                .type(UserType.CITIZEN)
                .password("pw")
                .mobileNumber("111")
                .bloodGroup(BloodGroup.A_POSITIVE)
                .gender(Gender.MALE)
                .guardianRelation(GuardianRelation.FATHER)
                .isIdentityVerified(false)
                .edittedCount(2)
                .build();
    }

    @Test
    void build_mapsCoreFieldsWithDigilockerFlag() {
        User oldUser = oldUser();
        User user = User.builder()
                .name("updated")
                .gender(Gender.FEMALE)
                .bloodGroup(BloodGroup.B_POSITIVE)
                .guardianRelation(GuardianRelation.MOTHER)
                .photo("http://cdn/photo.png")
                .identityVerifiedSource(UserConstants.IDENTITY_SOURCE_AADHAAR)
                .isIdentityVerified(true)
                .identityVerifiedDate(FixedTestTime.asDate())
                .digilockerid("DL-1")
                .build();

        Map<String, Object> inputs = UserUpdateInputsBuilder.build(user, oldUser, 9L, true);

        assertThat(inputs)
                .containsEntry(UserRepositoryParameterNames.ID, 1L)
                .containsEntry(UserRepositoryParameterNames.UUID, "old-uuid")
                .containsEntry(UserRepositoryParameterNames.GENDER, 1)
                .containsEntry(UserRepositoryParameterNames.DIGILOCKER_ID, "DL-1")
                .containsEntry(UserRepositoryParameterNames.IS_IDENTITY_VERIFIED, true);
    }

    @Test
    void build_withoutDigilockerId_omitsColumn() {
        Map<String, Object> inputs = UserUpdateInputsBuilder.build(
                User.builder().name("n").build(), oldUser(), 1L, false);

        assertThat(inputs).doesNotContainKey(UserRepositoryParameterNames.DIGILOCKER_ID);
    }

    @Test
    void resolveTargetIdAndUuid_prefersOldUser() {
        User oldUser = oldUser();
        User user = User.builder().id(99L).uuid("new").build();

        assertThat(UserUpdateInputsBuilder.resolveTargetId(user, oldUser)).isEqualTo(1L);
        assertThat(UserUpdateInputsBuilder.resolveTargetUuid(user, oldUser)).isEqualTo("old-uuid");
        assertThat(UserUpdateInputsBuilder.resolveTargetId(user, null)).isEqualTo(99L);
    }

    @Test
    void build_coversInvalidEnumsAndFallbacks() {
        User oldUser = oldUser();
        User user = User.builder()
                .bloodGroup(null)
                .gender(Gender.OTHERS)
                .guardianRelation(null)
                .type(UserType.CITIZEN)
                .password(" ")
                .photo("http://x/img")
                .build();

        Map<String, Object> inputs = UserUpdateInputsBuilder.build(user, oldUser, 3L, false);

        assertThat(inputs)
                .containsEntry(UserRepositoryParameterNames.BLOOD_GROUP, "A_POSITIVE")
                .containsEntry(UserRepositoryParameterNames.GUARDIAN_RELATION, "")
                .containsEntry(UserRepositoryParameterNames.GENDER, 3)
                .containsEntry(UserRepositoryParameterNames.PASSWORD, "pw")
                .containsEntry(UserRepositoryParameterNames.PHOTO, oldUser.getPhoto());
    }

    @Test
    void build_throws_on_null_user() {
        User missing = null;
        User previous = oldUser();
        assertThatThrownBy(() -> UserUpdateInputsBuilder.build(missing, previous, 1L, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("user and oldUser are required");
    }
}