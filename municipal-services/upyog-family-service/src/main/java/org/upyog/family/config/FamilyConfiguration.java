package org.upyog.family.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.egov.tracer.model.CustomException;
import org.upyog.family.util.FamilyConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Service configuration properties for upyog-family-service.
 *
 * <p>Contains integration host paths, MDMS master data settings, Kafka topic names,
 * and business threshold rules for the UPYOG platform.</p>
 *
 * <p>Strictly avoids default values inside &#64;Value annotations to adhere to strict validation guidelines.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FamilyConfiguration {

    @Value("${egov.idgen.host}")
    private String idGenHost;

    @Value("${egov.idgen.path}")
    private String idGenPath;

    @Value("${egov.idgen.family.id.name}")
    private String idGenFamilyIdName;

    @Value("${egov.idgen.member.id.name}")
    private String idGenMemberIdName;

    /**
     * IdGen format template name configured for generating sequential family registration application numbers (e.g. family.application.num).
     */
    @Value("${egov.idgen.family.application.num}")
    private String idGenApplicationNum;

    @Value("${egov.user.host}")
    private String userHost;

    @Value("${egov.user.search.path}")
    private String userSearchPath;

    @Value("${egov.user.search.v2.path}")
    private String userSearchV2Path;

    @Value("${egov.user.aadhaar.search.path}")
    private String userAadhaarSearchPath;

    @Value("${egov.user.login.v2.path}")
    private String userLoginV2Path;

    @Value("${egov.user.create.path}")
    private String userCreatePath;

    @Value("${state.level.tenant.id}")
    private String stateLevelTenantId;

    @Value("${egov.family.privileged.roles}")
    private String familyPrivilegedRoles;

    @Value("${egov.user.member.asset.sync.path}")
    private String userMemberAssetSyncPath;

    // Fix for PR Comment #10: Controls whether family creation/update fails if member asset sync fails
    @Value("${family.member.asset.sync.fail.on.error}")
    private Boolean failOnAssetSyncError;

    // Fix for PR Comment #14: Whether identity verification is mandatory for all members (including minors/dependents)
    @Value("${family.member.verification.mandatory.for.all}")
    private Boolean memberVerificationMandatoryForAll;

    @Value("${egov.filestore.host}")
    private String fileStoreHost;

    @Value("${egov.filestore.url.path}")
    private String fileStoreUrlPath;

    @Value("${egov.mdms.host}")
    private String mdmsHost;

    @Value("${egov.mdms.search.path}")
    private String mdmsSearchPath;

    @Value("${requester.services.dx.host}")
    private String requesterDxHost;

    @Value("${requester.services.dx.verify.otp.path}")
    private String requesterDxVerifyOtpPath;

    @Value("${family.consent.mock.enabled}")
    private Boolean mockConsentEnabled;

    @Value("${family.consent.mock.fixed.otp}")
    private String mockFixedOtp;

    @Value("${family.otp.verify.max.attempts}")
    private Integer familyOtpVerifyMaxAttempts;

    @Value("${family.otp.reference.ttl.minutes}")
    private Long familyOtpReferenceTtlMinutes;

    @Value("${family.consent.token.ttl.minutes}")
    private Long consentTokenTtlMinutes;

    @Value("${family.consent.consumed.replay.ttl.minutes}")
    private Long consumedReplayTtlMinutes;

    @Value("${family.sms.otp.message.template}")
    private String smsOtpMessageTemplate;

    @Value("${egov.otp.host}")
    private String otpHost;

    @Value("${egov.otp.create.path}")
    private String otpCreatePath;

    @Value("${egov.otp.validate.path}")
    private String otpValidatePath;

    @Value("${kafka.topics.notification.sms}")
    private String smsNotifTopic;

    @Value("${family.mdms.module}")
    private String mdmsFamilyModule;

    @Value("${family.mdms.relationship.master}")
    private String mdmsRelationshipMaster;

    @Value("${family.mdms.relationship.filter}")
    private String mdmsRelationshipFilter;

    @Value("${family.relationship.cache.ttl}")
    private Long relationshipCacheTtl;

    @Value("${family.mdms.configuration.master}")
    private String mdmsConfigurationMaster;

    @Value("${family.mdms.configuration.filter}")
    private String mdmsConfigurationFilter;

    @Value("${family.configuration.cache.ttl}")
    private Long configurationCacheTtl;

    @Value("${family.kafka.create.topic}")
    private String createFamilyTopic;

    @Value("${family.kafka.update.topic}")
    private String updateFamilyTopic;

    @Value("${family.kafka.split.topic}")
    private String splitFamilyTopic;

    @Value("${family.kafka.merge.topic}")
    private String mergeFamilyTopic;

    @Value("${family.kafka.add.member.topic}")
    private String addMemberTopic;

    @Value("${family.kafka.leave.family.topic}")
    private String leaveFamilyTopic;

    @Value("${family.kafka.assign.hof.topic}")
    private String assignHofTopic;

    @Value("${family.kafka.asset.property.save.topic}")
    private String saveAssetPropertyTopic;

    @Value("${family.kafka.asset.income.save.topic}")
    private String saveAssetIncomeTopic;

    @Value("${family.kafka.asset.vehicle.save.topic}")
    private String saveAssetVehicleTopic;

    @Value("${family.default.offset}")
    private Integer defaultOffset;

    @Value("${family.default.limit}")
    private Integer defaultLimit;

    @Value("${family.max.limit}")
    private Integer maxLimit;

    // Workflow Configuration
    @Value("${egov.workflow.host}")
    private String wfHost;

    @Value("${egov.workflow.transition.path}")
    private String wfTransitionPath;

    @Value("${egov.workflow.businessservice.search.path}")
    private String wfBusinessServiceSearchPath;

    @Value("${egov.workflow.processinstance.search.path}")
    private String wfProcessInstanceSearchPath;

    @Value("${family.workflow.business.service}")
    private String familyBusinessService;

    @Value("${family.workflow.module.name}")
    private String familyModuleName;

    // Rural Property IdGen & User Document Integration
    @Value("${egov.idgen.rural.property.id.name}")
    private String idGenRuralPropertyIdName;

    @Value("${egov.user.document.create.path}")
    private String userDocumentCreatePath;

    @Value("${egov.user.document.search.path}")
    private String userDocumentSearchPath;

    // Asset Authorization & Search Pagination
    @Value("${egov.asset.privileged.roles}")
    private String assetPrivilegedRoles;

    @Value("${egov.asset.search.default.limit}")
    private Integer assetSearchDefaultLimit;

    @Value("${egov.asset.search.max.limit}")
    private Integer assetSearchMaxLimit;

    @Value("${egov.asset.search.default.offset}")
    private Integer assetSearchDefaultOffset;

    // Income Identifier Type MDMS & Fallback Configuration
    @Value("${mdms.income.identifier.type.enabled}")
    private Boolean mdmsIncomeIdentifierTypeEnabled;

    @Value("${mdms.income.identifier.type.moduleName}")
    private String mdmsIncomeIdentifierTypeModuleName;

    @Value("${mdms.income.identifier.type.masterName}")
    private String mdmsIncomeIdentifierTypeMasterName;

    @Value("${mdms.income.identifier.type.filter}")
    private String mdmsIncomeIdentifierTypeFilter;

    @Value("${income.identifier.types.allowed}")
    private String allowedIncomeIdentifierTypes;

    @Value("${income.identifier.type.cache.ttl.millis}")
    private Long incomeIdentifierTypeCacheTtlMillis;

    // Property Service & Urban Property OTP Verification
    @Value("${property.service.host}")
    private String propertyServiceHost;

    @Value("${property.service.search.endpoint}")
    private String propertyServiceSearchEndpoint;

    @Value("${property.service.system.role}")
    private String propertyServiceSystemRole;

    @Value("${property.otp.fixed.enabled}")
    private Boolean propertyOtpFixedEnabled;

    @Value("${property.otp.fixed.value}")
    private String propertyOtpFixedValue;

    @Value("${property.otp.reference.ttl.ms}")
    private Long propertyOtpReferenceTtlMs;

    @Value("${property.otp.verify.max.attempts}")
    private Integer propertyOtpVerifyMaxAttempts;

    @Value("${property.consent.token.ttl.ms}")
    private Long propertyConsentTokenTtlMs;

    /**
     * Gets the configured time-to-live (TTL) for consent tokens in milliseconds.
     * Defaults to 15 minutes if not explicitly configured or non-positive.
     *
     * @return TTL duration in milliseconds
     */
    public long getConsentTokenTtlMs() {
        if (consentTokenTtlMinutes == null || consentTokenTtlMinutes <= 0) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "family.consent.token.ttl.minutes is not configured");
        }
        return consentTokenTtlMinutes * 60L * 1000L;
    }

    /**
     * Returns consumed consent replay cache TTL in milliseconds.
     *
     * @return replay cache TTL in milliseconds
     */
    public long getConsumedReplayTtlMs() {
        if (consumedReplayTtlMinutes == null || consumedReplayTtlMinutes <= 0) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "family.consent.consumed.replay.ttl.minutes is not configured");
        }
        return consumedReplayTtlMinutes * 60L * 1000L;
    }

    /**
     * Returns configured maximum failed OTP validation attempts per reference.
     *
     * @return max attempts, at least 1
     */
    public int getFamilyOtpVerifyMaxAttempts() {
        if (familyOtpVerifyMaxAttempts == null || familyOtpVerifyMaxAttempts < 1) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "family.otp.verify.max.attempts is not configured");
        }
        return familyOtpVerifyMaxAttempts;
    }

    /**
     * Returns OTP reference TTL in milliseconds.
     *
     * @return TTL in milliseconds
     */
    public long getFamilyOtpReferenceTtlMs() {
        if (familyOtpReferenceTtlMinutes == null || familyOtpReferenceTtlMinutes <= 0) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    "family.otp.reference.ttl.minutes is not configured");
        }
        return familyOtpReferenceTtlMinutes * 60L * 1000L;
    }

    /**
     * Resolves the configured set of privileged role codes permitted to access citizen assets.
     *
     * @return set of uppercase role codes
     */
    public Set<String> getAssetPrivilegedRoles() {
        if (StringUtils.isBlank(assetPrivilegedRoles)) {
            return Collections.emptySet();
        }
        return Arrays.stream(assetPrivilegedRoles.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());
    }

    /**
     * Resolves the configured set of privileged role codes permitted to access full family profile details across tenants.
     *
     * @return set of uppercase role codes
     */
    public Set<String> getFamilyPrivilegedRolesSet() {
        if (StringUtils.isBlank(familyPrivilegedRoles)) {
            return Collections.emptySet();
        }
        return Arrays.stream(familyPrivilegedRoles.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());
    }
}
