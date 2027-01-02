package org.upyog.family.domain.validator;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.util.AadhaarNumberUtils;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberAgricultureLandDetail;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;

import java.math.BigDecimal;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Shared validation component for household address details, member income lists,
 * citizen detail collections, and FileStore documents across family validators.
 */
@Component
public class FamilyDetailValidatorSupport {

    private static final Set<String> VALID_RELATION_TYPES = Set.of(
            FamilyConstants.RELATION_FATHER,
            FamilyConstants.RELATION_MOTHER,
            FamilyConstants.RELATION_SPOUSE
    );

    private final FamilyMasterDataService masterDataService;
    private final FileStoreClient fileStoreClient;

    /**
     * Constructs a {@link FamilyDetailValidatorSupport} with mandatory master-data and FileStore dependencies.
     *
     * @param masterDataService MDMS master validation service
     * @param fileStoreClient   FileStore existence validation client
     */
    @Autowired
    public FamilyDetailValidatorSupport(FamilyMasterDataService masterDataService,
                                        FileStoreClient fileStoreClient) {
        this.masterDataService = Objects.requireNonNull(masterDataService, "masterDataService must not be null");
        this.fileStoreClient = Objects.requireNonNull(fileStoreClient, "fileStoreClient must not be null");
    }

    /**
     * Validates mandatory address attributes across all household address entries.
     *
     * @param addressDetails list of family address detail records
     */
    public static void validateAddressDetails(List<FamilyAddressDetail> addressDetails) {
        if (addressDetails == null || addressDetails.isEmpty()) {
            return;
        }
        for (FamilyAddressDetail addr : addressDetails) {
            if (addr == null) {
                continue;
            }
            if (StringUtils.isBlank(addr.getHouseNo()) || StringUtils.isBlank(addr.getAddressLine1())
                    || StringUtils.isBlank(addr.getCity()) || StringUtils.isBlank(addr.getLocality())
                    || StringUtils.isBlank(addr.getPincode())) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_ADDRESS_MANDATORY_FIELDS);
            }
        }
    }

    /**
     * Validates mandatory address attributes, MDMS ownership/electricity consumption codes,
     * and optional FileStore document references (electricity bill and address proof) when provided.
     * Electricity bill upload is explicitly non-mandatory.
     *
     * @param addressDetails list of family address detail records
     * @param requestInfo    request context envelope
     * @param tenantId       tenant identifier
     */
    public void validateAddressDetails(List<FamilyAddressDetail> addressDetails,
                                       RequestInfo requestInfo,
                                       String tenantId) {
        validateAddressDetails(addressDetails);
        if (addressDetails == null || addressDetails.isEmpty()) {
            return;
        }
        for (FamilyAddressDetail addr : addressDetails) {
            if (addr == null) {
                continue;
            }
            masterDataService.validateHouseholdPropertyOwnership(requestInfo, tenantId, addr.getPropertyOwnership());
            masterDataService.validateElectricityConsumerSource(requestInfo, tenantId, addr.getElectricityConsumerSource());
            validateFileStoreId(tenantId, addr.getElectricityBillFilestoreId());
            validateFileStoreId(tenantId, addr.getAddressProofFilestoreId());
        }
    }

    /**
     * Validates member income entries, strictly positive income figures (> 0), MDMS {@code IncomeSource} codes,
     * and attached income/tax proof documents.
     *
     * @param incomes     list of income declarations
     * @param requestInfo request context envelope
     * @param tenantId    tenant identifier
     */
    public void validateIncomes(List<UserIncomeDetail> incomes,
                                RequestInfo requestInfo,
                                String tenantId) {
        if (incomes == null || incomes.isEmpty()) {
            return;
        }
        for (UserIncomeDetail income : incomes) {
            if (income == null) {
                continue;
            }
            if (income.getAnnualIncome() != null && income.getAnnualIncome().compareTo(BigDecimal.ZERO) <= 0) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_ANNUAL_INCOME_GREATER_THAN_ZERO);
            }
            if (StringUtils.isNotBlank(income.getSourceOfIncome())
                    && !AssetConstants.SOURCE_UNEMPLOYED.equalsIgnoreCase(income.getSourceOfIncome().trim())) {
                masterDataService.validateIncomeSource(requestInfo, tenantId, income.getSourceOfIncome());
            }
            validateUserDocument(tenantId, income.getSalaryProofDocument());
            validateUserDocument(tenantId, income.getTaxProofDocument());
        }
    }

    /**
     * Validates structured member detail lists, formats (Voter ID / Aadhaar), MDMS codes,
     * divorced spouse edge cases, and attached proof documents against UPYOG MDMS.
     *
     * @param member      family member contract
     * @param tenantId    tenant identifier
     * @param requestInfo request context envelope
     */
    public void validateMemberDetailsAndDocuments(FamilyMember member, String tenantId, RequestInfo requestInfo) {
        if (member == null) {
            return;
        }
        validateVoterIdFormat(member);
        masterDataService.validateMaritalStatus(requestInfo, tenantId, member.getMaritalStatus());
        masterDataService.validateDisabilityType(requestInfo, tenantId, member.getDivyangType());

        validateFamilyDocuments(member.getDocuments(), tenantId);
        validateFileStoreId(tenantId, member.getVoterIdDocFilestoreId());
        validateFileStoreId(tenantId, member.getDivyangDocFilestoreId());

        validateEducationalDetails(member, tenantId, requestInfo);
        validateAgricultureLandDetails(member, tenantId, requestInfo);
        validatePobDetails(member, tenantId, requestInfo);
        validateRelationDetails(member, tenantId);
    }

    private void validateEducationalDetails(FamilyMember member, String tenantId, RequestInfo requestInfo) {
        if (member.getEducationalDetails() == null) {
            return;
        }
        for (FamilyMemberEducationalDetail ed : member.getEducationalDetails()) {
            if (ed == null) {
                continue;
            }
            if (StringUtils.isBlank(ed.getEducationQualification())) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_EDUCATION_QUALIFICATION_MANDATORY);
            }
            masterDataService.validateEducationQualification(requestInfo, tenantId, ed.getEducationQualification());
        }
    }

    private void validateAgricultureLandDetails(FamilyMember member, String tenantId, RequestInfo requestInfo) {
        if (member.getAgricultureLandDetails() == null) {
            return;
        }
        for (FamilyMemberAgricultureLandDetail ag : member.getAgricultureLandDetails()) {
            if (ag == null) {
                continue;
            }
            masterDataService.validateLandUnit(requestInfo, tenantId, ag.getLandUnit());
            masterDataService.validateDistrict(requestInfo, tenantId, ag.getDistrict());
        }
    }

    private void validatePobDetails(FamilyMember member, String tenantId, RequestInfo requestInfo) {
        if (member.getPobDetails() == null) {
            return;
        }
        for (FamilyMemberPobDetail pob : member.getPobDetails()) {
            if (pob == null) {
                continue;
            }
            String area = StringUtils.trimToEmpty(pob.getAreaType()).toUpperCase();
            if (!FamilyConstants.LOCALITY_TYPE_URBAN.equals(area) && !FamilyConstants.LOCALITY_TYPE_RURAL.equals(area)) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_POB_AREA_TYPE_INVALID);
            }
            masterDataService.validateDistrict(requestInfo, tenantId, pob.getDistrict());
        }
    }

    /**
     * Validates and normalizes {@code voterIdNumber} to uppercase Indian EPIC format ({@code ^[A-Z]{3}[0-9]{7}$}).
     *
     * @param member family member contract
     */
    private void validateVoterIdFormat(FamilyMember member) {
        if (StringUtils.isBlank(member.getVoterIdNumber())) {
            return;
        }
        String normalized = member.getVoterIdNumber().trim().toUpperCase();
        if (!normalized.matches(FamilyConstants.VOTER_ID_REGEX)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_INVALID_VOTER_ID_FORMAT);
        }
        member.setVoterIdNumber(normalized);
    }

    /**
     * Validates parental and spouse relation records, enforcing UIDAI Aadhaar format on relations,
     * verifying death certificate FileStore IDs, and stripping empty {@code SPOUSE} stubs when
     * {@code maritalStatus} is {@code DIVORCED} or {@code UNMARRIED}.
     *
     * @param member   family member contract
     * @param tenantId tenant identifier
     */
    private void validateRelationDetails(FamilyMember member, String tenantId) {
        if (member.getRelationDetails() == null) {
            return;
        }
        String maritalStatus = StringUtils.trimToEmpty(member.getMaritalStatus()).toUpperCase();
        boolean spouseNotApplicable = FamilyConstants.MARITAL_STATUS_DIVORCED.equals(maritalStatus)
                || FamilyConstants.MARITAL_STATUS_UNMARRIED.equals(maritalStatus);

        Iterator<FamilyMemberRelationDetail> iterator = member.getRelationDetails().iterator();
        while (iterator.hasNext()) {
            FamilyMemberRelationDetail rel = iterator.next();
            if (rel == null || removeEmptySpouseStub(iterator, rel, spouseNotApplicable)) {
                continue;
            }
            validateOneRelationDetail(tenantId, rel);
        }
    }

    private void validateOneRelationDetail(String tenantId, FamilyMemberRelationDetail rel) {
        String relType = StringUtils.trimToEmpty(rel.getRelationType()).toUpperCase();
        if (StringUtils.isBlank(relType) || rel.getIsAlive() == null
                || StringUtils.isBlank(rel.getFirstName())) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_RELATION_MANDATORY_FIELDS);
        }
        if (!VALID_RELATION_TYPES.contains(relType)) {
            throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                    FamilyConstants.MSG_INVALID_RELATION_TYPE_PREFIX + rel.getRelationType()
                            + FamilyConstants.MSG_ALLOWED_RELATION_TYPES_SUFFIX);
        }
        rel.setRelationType(relType);
        if (StringUtils.isNotBlank(rel.getAadhaarNumber())) {
            String normalizedAadhaar = AadhaarNumberUtils.normalizeToTwelveDigits(rel.getAadhaarNumber());
            if (normalizedAadhaar == null) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                        FamilyConstants.MSG_INVALID_RELATION_AADHAAR_FORMAT);
            }
            rel.setAadhaarNumber(normalizedAadhaar);
        }
        validateFileStoreId(tenantId, rel.getDeathCertificateFilestoreId());
    }

    /**
     * Checks whether a {@link FamilyMemberRelationDetail} entry carries no populated relation data.
     *
     * @param rel relation entry
     * @return true when all descriptive fields are unset or blank
     */
    private boolean removeEmptySpouseStub(Iterator<FamilyMemberRelationDetail> iterator,
                                         FamilyMemberRelationDetail rel,
                                         boolean spouseNotApplicable) {
        String relType = StringUtils.trimToEmpty(rel.getRelationType()).toUpperCase();
        if (spouseNotApplicable && FamilyConstants.RELATION_SPOUSE.equals(relType) && isEmptySpouseStub(rel)) {
            iterator.remove();
            return true;
        }
        return false;
    }

    private boolean isEmptySpouseStub(FamilyMemberRelationDetail rel) {
        return rel.getIsAlive() == null
                && StringUtils.isBlank(rel.getFirstName())
                && StringUtils.isBlank(rel.getLastName())
                && StringUtils.isBlank(rel.getAadhaarNumber())
                && StringUtils.isBlank(rel.getDeathDate())
                && StringUtils.isBlank(rel.getDeathCertificateFilestoreId());
    }

    /**
     * Validates that all supplied {@link FamilyDocument} entries contain a valid FileStore ID.
     *
     * @param documents list of family or member document entries
     * @param tenantId  tenant identifier
     */
    public void validateFamilyDocuments(List<FamilyDocument> documents, String tenantId) {
        if (documents == null || documents.isEmpty()) {
            return;
        }
        for (FamilyDocument doc : documents) {
            if (doc == null) {
                continue;
            }
            if (StringUtils.isBlank(doc.getFilestoreId())) {
                throw new CustomException(FamilyConstants.ERROR_FILESTORE_NOT_FOUND,
                        FamilyConstants.MSG_DOCUMENT_FILESTORE_ID_MANDATORY);
            }
            validateFileStoreId(tenantId, doc.getFilestoreId());
        }
    }

    private void validateUserDocument(String tenantId, UserDocument doc) {
        if (doc == null) {
            return;
        }
        if (StringUtils.isBlank(doc.getFilestoreId())) {
            throw new CustomException(FamilyConstants.ERROR_FILESTORE_NOT_FOUND,
                    FamilyConstants.MSG_DOCUMENT_FILESTORE_ID_MANDATORY);
        }
        validateFileStoreId(tenantId, doc.getFilestoreId());
    }

    private void validateFileStoreId(String tenantId, String filestoreId) {
        if (StringUtils.isBlank(filestoreId)) {
            return;
        }
        if (!fileStoreClient.validateFileExists(tenantId, filestoreId)) {
            throw new CustomException(FamilyConstants.ERROR_FILESTORE_NOT_FOUND,
                    FamilyConstants.MSG_FILESTORE_NOT_FOUND_PREFIX + filestoreId);
        }
    }
}
