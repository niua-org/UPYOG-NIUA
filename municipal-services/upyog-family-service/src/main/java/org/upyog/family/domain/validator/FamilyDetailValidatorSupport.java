package org.upyog.family.domain.validator;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.util.AssetConstants;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberEducationalDetail;
import org.upyog.family.web.contract.FamilyMemberPobDetail;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * Shared validation component for household address details, member income lists,
 * citizen detail collections, and FileStore documents across family validators.
 */
@Component
public class FamilyDetailValidatorSupport {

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
                        "houseNo, addressLine1, city, locality, and pincode are mandatory in addressDetails");
            }
        }
    }

    /**
     * Validates member income entries, non-negative income figures, MDMS occupation codes,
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
            if (income.getAnnualIncome() != null && income.getAnnualIncome().compareTo(BigDecimal.ZERO) < 0) {
                throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST, "Annual income cannot be negative.");
            }
            if (StringUtils.isNotBlank(income.getSourceOfIncome())
                    && !AssetConstants.SOURCE_UNEMPLOYED.equalsIgnoreCase(income.getSourceOfIncome().trim())) {
                masterDataService.validateOccupation(requestInfo, tenantId, income.getSourceOfIncome());
            }
            validateUserDocument(tenantId, income.getSalaryProofDocument());
            validateUserDocument(tenantId, income.getTaxProofDocument());
        }
    }

    /**
     * Validates structured member detail lists (education, place of birth, relations) and attached proof documents.
     *
     * @param member   family member contract
     * @param tenantId tenant identifier
     */
    public void validateMemberDetailsAndDocuments(FamilyMember member, String tenantId) {
        if (member == null) {
            return;
        }
        validateFamilyDocuments(member.getDocuments(), tenantId);
        validateFileStoreId(tenantId, member.getVoterIdDocFilestoreId());
        validateFileStoreId(tenantId, member.getDivyangDocFilestoreId());

        if (member.getEducationalDetails() != null) {
            for (FamilyMemberEducationalDetail ed : member.getEducationalDetails()) {
                if (ed != null && StringUtils.isBlank(ed.getEducationQualification())) {
                    throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                            "educationQualification is mandatory in educationalDetails");
                }
            }
        }
        if (member.getPobDetails() != null) {
            for (FamilyMemberPobDetail pob : member.getPobDetails()) {
                if (pob == null) {
                    continue;
                }
                String area = StringUtils.trimToEmpty(pob.getAreaType()).toUpperCase();
                if (!FamilyConstants.LOCALITY_TYPE_URBAN.equals(area) && !FamilyConstants.LOCALITY_TYPE_RURAL.equals(area)) {
                    throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                            "areaType in pobDetails must be URBAN or RURAL");
                }
            }
        }
        if (member.getRelationDetails() != null) {
            for (FamilyMemberRelationDetail rel : member.getRelationDetails()) {
                if (rel == null) {
                    continue;
                }
                if (StringUtils.isBlank(rel.getRelationType()) || rel.getIsAlive() == null
                        || StringUtils.isBlank(rel.getFirstName())) {
                    throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                            "relationType, isAlive, and firstName are mandatory in relationDetails");
                }
                validateFileStoreId(tenantId, rel.getDeathCertificateFilestoreId());
            }
        }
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
