package org.upyog.family.domain.validator;

import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.util.FamilyConstants;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyDocument;
import org.upyog.family.web.contract.FamilyEducationalDetail;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.FamilyPobDetail;
import org.upyog.family.web.contract.UserDocument;
import org.upyog.family.web.contract.UserIncomeDetail;

import java.math.BigDecimal;
import java.util.List;

/**
 * Shared validation routines for address details, member income lists,
 * citizen detail collections, and FileStore documents across family validators.
 */
public final class FamilyDetailValidatorSupport {

    private FamilyDetailValidatorSupport() {
    }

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

    public static void validateIncomes(List<UserIncomeDetail> incomes,
                                       RequestInfo requestInfo,
                                       String tenantId,
                                       FamilyMasterDataService masterDataService,
                                       FileStoreClient fileStoreClient) {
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
                    && !"UNEMPLOYED".equalsIgnoreCase(income.getSourceOfIncome().trim())
                    && masterDataService != null) {
                masterDataService.validateOccupation(requestInfo, tenantId, income.getSourceOfIncome());
            }
            validateUserDocument(tenantId, income.getSalaryProofDocument(), fileStoreClient);
            validateUserDocument(tenantId, income.getTaxProofDocument(), fileStoreClient);
        }
    }

    public static void validateMemberDetailsAndDocuments(FamilyMember member,
                                                         String tenantId,
                                                         FileStoreClient fileStoreClient) {
        if (member == null) {
            return;
        }
        validateFamilyDocuments(member.getDocuments(), tenantId, fileStoreClient);
        validateFileStoreId(tenantId, member.getVoterIdDocFilestoreId(), fileStoreClient);
        validateFileStoreId(tenantId, member.getDivyangDocFilestoreId(), fileStoreClient);

        if (member.getEducationalDetails() != null) {
            for (FamilyEducationalDetail ed : member.getEducationalDetails()) {
                if (ed != null && StringUtils.isBlank(ed.getEducationQualification())) {
                    throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                            "educationQualification is mandatory in educationalDetails");
                }
            }
        }
        if (member.getPobDetails() != null) {
            for (FamilyPobDetail pob : member.getPobDetails()) {
                if (pob == null) continue;
                String area = StringUtils.trimToEmpty(pob.getAreaType()).toUpperCase();
                if (!FamilyConstants.LOCALITY_TYPE_URBAN.equals(area) && !FamilyConstants.LOCALITY_TYPE_RURAL.equals(area)) {
                    throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                            "areaType in pobDetails must be URBAN or RURAL");
                }
            }
        }
        if (member.getRelationDetails() != null) {
            for (FamilyMemberRelationDetail rel : member.getRelationDetails()) {
                if (rel == null) continue;
                if (StringUtils.isBlank(rel.getRelationType()) || rel.getIsAlive() == null
                        || StringUtils.isBlank(rel.getFirstName())) {
                    throw new CustomException(FamilyConstants.ERROR_INVALID_REQUEST,
                            "relationType, isAlive, and firstName are mandatory in relationDetails");
                }
                validateFileStoreId(tenantId, rel.getDeathCertificateFilestoreId(), fileStoreClient);
            }
        }
    }

    public static void validateFamilyDocuments(List<FamilyDocument> documents,
                                               String tenantId,
                                               FileStoreClient fileStoreClient) {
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
            validateFileStoreId(tenantId, doc.getFilestoreId(), fileStoreClient);
        }
    }

    private static void validateUserDocument(String tenantId, UserDocument doc, FileStoreClient fileStoreClient) {
        if (doc == null) {
            return;
        }
        if (StringUtils.isBlank(doc.getFilestoreId())) {
            throw new CustomException(FamilyConstants.ERROR_FILESTORE_NOT_FOUND,
                    FamilyConstants.MSG_DOCUMENT_FILESTORE_ID_MANDATORY);
        }
        validateFileStoreId(tenantId, doc.getFilestoreId(), fileStoreClient);
    }

    private static void validateFileStoreId(String tenantId, String filestoreId, FileStoreClient fileStoreClient) {
        if (StringUtils.isBlank(filestoreId) || fileStoreClient == null) {
            return;
        }
        if (!fileStoreClient.validateFileExists(tenantId, filestoreId)) {
            throw new CustomException(FamilyConstants.ERROR_FILESTORE_NOT_FOUND,
                    FamilyConstants.MSG_FILESTORE_NOT_FOUND_PREFIX + filestoreId);
        }
    }
}
