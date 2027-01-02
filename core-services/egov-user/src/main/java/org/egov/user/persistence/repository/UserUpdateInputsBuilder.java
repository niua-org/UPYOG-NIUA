package org.egov.user.persistence.repository;

import org.apache.commons.lang3.StringUtils;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.util.DateTimes;

import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.util.Objects.isNull;
import static org.egov.user.persistence.repository.UserRepositoryParameterNames.*;

/**
 * Builds named JDBC parameter maps for {@link UserRepository#update} and {@link UserRepository#updateV2}.
 */
final class UserUpdateInputsBuilder {

    private static final List<BloodGroup> BLOOD_GROUPS = Arrays.asList(BloodGroup.values());
    private static final List<GuardianRelation> GUARDIAN_RELATIONS = Arrays.asList(GuardianRelation.values());
    private static final List<UserType> USER_TYPES = Arrays.asList(UserType.values());

    private UserUpdateInputsBuilder() {
    }

    static Map<String, Object> build(User user, User oldUser, long userId, boolean includeDigilockerId) {
        if (user == null || oldUser == null) {
            throw new IllegalArgumentException("user and oldUser are required");
        }
        Map<String, Object> inputs = new HashMap<>();
        Long targetId = resolveTargetId(user, oldUser);
        String targetUuid = resolveTargetUuid(user, oldUser);

        inputs.put(ID, targetId != null ? targetId : -1L);
        inputs.put(UUID, targetUuid != null ? targetUuid : "");
        inputs.put(USERNAME, oldUser.getUsername());
        inputs.put(TYPE, oldUser.getType().toString());
        inputs.put(TENANT_ID, oldUser.getTenantId());
        inputs.put(AADHAAR_NUMBER, user.getAadhaarNumber());

        putIfNullElse(inputs, ACCOUNT_LOCKED, user.getAccountLocked(), oldUser.getAccountLocked());
        putIfNullElse(inputs, ACCOUNT_LOCKED_DATE, user.getAccountLockedDate(), oldUser.getAccountLockedDate());

        inputs.put(ACTIVE, user.getActive());
        inputs.put(ALT_CONTACT_NUMBER, user.getAltContactNumber());
        inputs.put(BLOOD_GROUP, resolveBloodGroup(user, oldUser));
        inputs.put(DOB, user.getDob() != null ? user.getDob() : oldUser.getDob());
        inputs.put(EMAIL_ID, user.getEmailId());
        inputs.put(GENDER, resolveGenderCode(user.getGender()));
        inputs.put(GUARDIAN, user.getGuardian());
        inputs.put(GUARDIAN_RELATION, resolveGuardianRelation(user.getGuardianRelation()));
        inputs.put(IDENTIFICATION_MARK, user.getIdentificationMark());
        inputs.put(LOCALE, user.getLocale());
        inputs.put(MOBILE_NUMBER, user.getMobileNumber() != null ? user.getMobileNumber() : oldUser.getMobileNumber());
        inputs.put(NAME, user.getName());
        inputs.put(PAN, user.getPan());
        inputs.put(PASSWORD, StringUtils.isNotBlank(user.getPassword()) ? user.getPassword() : oldUser.getPassword());
        inputs.put(PHOTO, resolvePhoto(user, oldUser));
        inputs.put(PASSWORD_EXPIRY_DATE,
                user.getPasswordExpiryDate() != null ? user.getPasswordExpiryDate() : oldUser.getPasswordExpiryDate());
        inputs.put(SALUTATION, user.getSalutation());
        inputs.put(SIGNATURE, user.getSignature());
        inputs.put(TITLE, user.getTitle());
        if (includeDigilockerId) {
            inputs.put(DIGILOCKER_ID, user.getDigilockerid());
        }
        inputs.put(USER_TYPE, resolveUserType(user, oldUser));
        inputs.put(ALTERNATE_MOBILE, user.getAlternateMobileNumber());

        inputs.put(FATHER_NAME, firstNonNull(user.getFatherName(), oldUser != null ? oldUser.getFatherName() : null));
        inputs.put(MOTHER_NAME, firstNonNull(user.getMotherName(), oldUser != null ? oldUser.getMotherName() : null));
        inputs.put(SPOUSE_NAME, firstNonNull(user.getSpouseName(), oldUser != null ? oldUser.getSpouseName() : null));
        inputs.put(CASTE, firstNonNull(user.getCaste(), oldUser != null ? oldUser.getCaste() : null));
        inputs.put(IS_SPECIALLY_ABLED, resolveBooleanWithFallback(user.getIsSpeciallyAbled(), oldUser, User::getIsSpeciallyAbled));

        IdentityFields identity = resolveIdentityFields(user, oldUser);
        inputs.put(IS_IDENTITY_VERIFIED, identity.verified());
        inputs.put(IDENTITY_VERIFIED_DATE, identity.verifiedDate());
        inputs.put(IDENTITY_VERIFIED_SOURCE, identity.verifiedSource());
        inputs.put(LAST_RESYNC_DATE, firstNonNull(user.getLastResyncDate(), oldUser != null ? oldUser.getLastResyncDate() : null));

        int currentEditCount = oldUser != null && oldUser.getEdittedCount() != null ? oldUser.getEdittedCount() : 0;
        int nextEditCount = user.getEdittedCount() != null ? user.getEdittedCount() : currentEditCount + 1;
        inputs.put(EDITED_COUNT, nextEditCount);
        inputs.put(LAST_LOGIN_METHOD, firstNonNull(user.getLastLoginMethod(), oldUser != null ? oldUser.getLastLoginMethod() : null));
        inputs.put(LAST_MODIFIED_DATE, DateTimes.nowAsLegacyDate());
        inputs.put(LAST_MODIFIED_BY, userId);
        return inputs;
    }

    static Long resolveTargetId(User user, User oldUser) {
        if (oldUser != null && oldUser.getId() != null) {
            return oldUser.getId();
        }
        return user != null ? user.getId() : null;
    }

    static String resolveTargetUuid(User user, User oldUser) {
        if (oldUser != null && oldUser.getUuid() != null) {
            return oldUser.getUuid();
        }
        return user != null ? user.getUuid() : null;
    }

    private static void putIfNullElse(Map<String, Object> inputs, String key, Object candidate, Object fallback) {
        if (isNull(candidate)) {
            inputs.put(key, fallback);
        } else {
            inputs.put(key, candidate);
        }
    }

    private static String resolveBloodGroup(User user, User oldUser) {
        BloodGroup candidate = user.getBloodGroup();
        if (candidate == null && oldUser != null) {
            candidate = oldUser.getBloodGroup();
        }
        return candidate != null && BLOOD_GROUPS.contains(candidate) ? candidate.toString() : "";
    }

    private static int resolveGenderCode(Gender gender) {
        if (gender == null) {
            return 0;
        }
        if (Gender.FEMALE.equals(gender)) {
            return 1;
        }
        if (Gender.MALE.equals(gender)) {
            return 2;
        }
        if (Gender.OTHERS.equals(gender)) {
            return 3;
        }
        if (Gender.TRANSGENDER.equals(gender)) {
            return 4;
        }
        return 0;
    }

    private static String resolveGuardianRelation(GuardianRelation relation) {
        if (relation == null) {
            return "";
        }
        return GUARDIAN_RELATIONS.contains(relation) ? relation.toString() : "";
    }

    private static String resolvePhoto(User user, User oldUser) {
        if (oldUser != null && user.getPhoto() != null && user.getPhoto().contains("http")) {
            return oldUser.getPhoto();
        }
        return user.getPhoto();
    }

    private static String resolveUserType(User user, User oldUser) {
        if (user.getType() != null) {
            return USER_TYPES.contains(user.getType()) ? user.getType().toString() : "";
        }
        return oldUser.getType().toString();
    }

    private static Boolean resolveBooleanWithFallback(Boolean value, User oldUser, java.util.function.Function<User, Boolean> getter) {
        if (value != null) {
            return value;
        }
        if (oldUser != null && getter.apply(oldUser) != null) {
            return getter.apply(oldUser);
        }
        return false;
    }

    private static <T> T firstNonNull(T primary, T fallback) {
        return primary != null ? primary : fallback;
    }

    private static IdentityFields resolveIdentityFields(User user, User oldUser) {
        boolean authSource = isTrustedIdentitySource(user.getIdentityVerifiedSource());
        Boolean verified = resolveTrustedIdentityBoolean(authSource, user.getIsIdentityVerified(),
                oldUser != null ? oldUser.getIsIdentityVerified() : null);
        Date verifiedDate = resolveTrustedIdentityDate(authSource, user.getIdentityVerifiedDate(),
                oldUser != null ? oldUser.getIdentityVerifiedDate() : null);
        String verifiedSource = resolveTrustedIdentityString(authSource, user.getIdentityVerifiedSource(),
                oldUser != null ? oldUser.getIdentityVerifiedSource() : null);
        return new IdentityFields(verified, verifiedDate, verifiedSource);
    }

    private static boolean isTrustedIdentitySource(String source) {
        return source != null
                && (UserConstants.IDENTITY_SOURCE_AADHAAR.equalsIgnoreCase(source)
                || UserConstants.IDENTITY_SOURCE_DIGILOCKER.equalsIgnoreCase(source)
                || UserConstants.IDENTITY_SOURCE_FAMILY_ID.equalsIgnoreCase(source));
    }

    private static Boolean resolveTrustedIdentityBoolean(boolean authSource, Boolean incoming, Boolean existing) {
        if (existing != null) {
            if (authSource && incoming != null) {
                return incoming;
            }
            return existing;
        }
        if (authSource && incoming != null) {
            return incoming;
        }
        return false;
    }

    private static Date resolveTrustedIdentityDate(boolean authSource, Date incoming, Date existing) {
        if (existing != null) {
            if (authSource && incoming != null) {
                return incoming;
            }
            return existing;
        }
        if (authSource && incoming != null) {
            return incoming;
        }
        return null;
    }

    private static String resolveTrustedIdentityString(boolean authSource, String incoming, String existing) {
        if (existing != null) {
            if (authSource && incoming != null) {
                return incoming;
            }
            return existing;
        }
        if (authSource && incoming != null) {
            return incoming;
        }
        return null;
    }

    private record IdentityFields(Boolean verified, Date verifiedDate, String verifiedSource) {
    }
}