package org.upyog.family.domain.validator;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.persistence.repository.FileStoreClient;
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
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

class FamilyDetailValidatorSupportBranchCoverageTest {

    private FamilyMasterDataService masterDataService;
    private FileStoreClient fileStoreClient;
    private FamilyDetailValidatorSupport support;
    private RequestInfo requestInfo;

    @BeforeEach
    void setUp() {
        masterDataService = mock(FamilyMasterDataService.class);
        fileStoreClient = mock(FileStoreClient.class);
        support = new FamilyDetailValidatorSupport(masterDataService, fileStoreClient);
        requestInfo = new RequestInfo();
        when(fileStoreClient.validateFileExists(anyString(), anyString())).thenReturn(true);
    }

    @Test
    void validateAddressDetails_staticCoversNullEmptyAndMandatory() {
        assertDoesNotThrow(() -> FamilyDetailValidatorSupport.validateAddressDetails(null));
        assertDoesNotThrow(() -> FamilyDetailValidatorSupport.validateAddressDetails(List.of()));
        List<FamilyAddressDetail> list = new ArrayList<>();
        list.add(null);
        list.add(FamilyAddressDetail.builder().houseNo("1").addressLine1("l").city("c")
                .locality("loc").pincode("123456").build());
        assertDoesNotThrow(() -> FamilyDetailValidatorSupport.validateAddressDetails(list));
        List<FamilyAddressDetail> missingMandatory = List.of(FamilyAddressDetail.builder().houseNo("").build());
        CustomExceptionTestSupport.assertThrows( () -> FamilyDetailValidatorSupport.validateAddressDetails(missingMandatory));
    }

    @Test
    void validateAddressDetails_withFileStoreAndMdms() {
        FamilyAddressDetail addr = FamilyAddressDetail.builder()
                .houseNo("1").addressLine1("l").city("c").locality("loc").pincode("123456")
                .electricityBillFilestoreId("fs-e")
                .addressProofFilestoreId("fs-a")
                .propertyOwnership("OWNED")
                .electricityConsumerSource("SOURCE")
                .build();
        assertDoesNotThrow(() -> support.validateAddressDetails(List.of(addr), requestInfo, "pg"));
        when(fileStoreClient.validateFileExists("pg", "fs-bad")).thenReturn(false);
        addr.setAddressProofFilestoreId("fs-bad");
        List<FamilyAddressDetail> invalidAddress = List.of(addr);
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateAddressDetails(invalidAddress, requestInfo, "pg"));
    }

    @Test
    void validateIncomes_branches() {
        assertDoesNotThrow(() -> support.validateIncomes(null, requestInfo, "pg"));
        UserIncomeDetail badIncome = UserIncomeDetail.builder().annualIncome(BigDecimal.ZERO).build();
        List<UserIncomeDetail> badIncomes = List.of(badIncome);
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateIncomes(badIncomes, requestInfo, "pg"));
        UserIncomeDetail unemployed = UserIncomeDetail.builder()
                .sourceOfIncome(AssetConstants.SOURCE_UNEMPLOYED)
                .build();
        List<UserIncomeDetail> incomeList = new ArrayList<>();
        incomeList.add(unemployed);
        incomeList.add(null);
        assertDoesNotThrow(() -> support.validateIncomes(incomeList, requestInfo, "pg"));
        UserIncomeDetail withDocs = UserIncomeDetail.builder()
                .sourceOfIncome("SALARIED")
                .annualIncome(new BigDecimal("10"))
                .salaryProofDocument(UserDocument.builder().build())
                .build();
        List<UserIncomeDetail> invalidDocIncomes = List.of(withDocs);
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateIncomes(invalidDocIncomes, requestInfo, "pg"));
    }

    @Test
    void validateMemberDetailsAndDocuments_coversChildLists() {
        FamilyMember member = FamilyMember.builder()
                .voterIdNumber("ABC1234567")
                .educationalDetails(new ArrayList<>(List.of(FamilyMemberEducationalDetail.builder()
                        .educationQualification("GRAD").build())))
                .agricultureLandDetails(List.of(FamilyMemberAgricultureLandDetail.builder()
                        .landUnit("ACRE").district("D1").build()))
                .pobDetails(List.of(FamilyMemberPobDetail.builder()
                        .areaType(FamilyConstants.LOCALITY_TYPE_URBAN).district("D1").build()))
                .documents(List.of(FamilyDocument.builder().filestoreId("fs-d").build()))
                .relationDetails(List.of(FamilyMemberRelationDetail.builder()
                        .relationType(FamilyConstants.RELATION_FATHER)
                        .isAlive(true)
                        .firstName("Ram")
                        .build()))
                .build();
        assertDoesNotThrow(() -> support.validateMemberDetailsAndDocuments(member, "pg", requestInfo));
        assertEquals("ABC1234567", member.getVoterIdNumber());
    }

    @Test
    void validateRelationDetails_spouseStubRemovalAndAadhaar() {
        FamilyMember divorced = FamilyMember.builder()
                .maritalStatus(FamilyConstants.MARITAL_STATUS_DIVORCED)
                .relationDetails(new ArrayList<>(List.of(
                        FamilyMemberRelationDetail.builder()
                                .relationType(FamilyConstants.RELATION_SPOUSE)
                                .build())))
                .build();
        assertDoesNotThrow(() -> support.validateMemberDetailsAndDocuments(divorced, "pg", requestInfo));
        assertTrue(divorced.getRelationDetails().isEmpty());

        FamilyMember badRel = FamilyMember.builder()
                .relationDetails(List.of(FamilyMemberRelationDetail.builder()
                        .relationType("COUSIN")
                        .isAlive(true)
                        .firstName("X")
                        .build()))
                .build();
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateMemberDetailsAndDocuments(badRel, "pg", requestInfo));

        FamilyMember aadhaarRel = FamilyMember.builder()
                .relationDetails(List.of(FamilyMemberRelationDetail.builder()
                        .relationType(FamilyConstants.RELATION_MOTHER)
                        .isAlive(false)
                        .firstName("Gita")
                        .aadhaarNumber("234567890124")
                        .deathCertificateFilestoreId("fs-death")
                        .build()))
                .build();
        assertDoesNotThrow(() -> support.validateMemberDetailsAndDocuments(aadhaarRel, "pg", requestInfo));
    }

    @Test
    void validateFamilyDocuments_andPobAreaInvalid() {
        List<FamilyDocument> missingFilestore = List.of(FamilyDocument.builder().build());
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateFamilyDocuments(missingFilestore, "pg"));
        FamilyMember pobBad = FamilyMember.builder()
                .pobDetails(List.of(FamilyMemberPobDetail.builder().areaType("INVALID").district("D").build()))
                .build();
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateMemberDetailsAndDocuments(pobBad, "pg", requestInfo));
        FamilyMember missingEducation = FamilyMember.builder()
                .educationalDetails(List.of(FamilyMemberEducationalDetail.builder().build())).build();
        CustomExceptionTestSupport.assertThrows( () -> support.validateMemberDetailsAndDocuments(missingEducation, "pg", requestInfo));
    }
}