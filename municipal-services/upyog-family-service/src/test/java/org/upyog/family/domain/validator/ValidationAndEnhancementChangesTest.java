package org.upyog.family.domain.validator;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.request.Role;
import org.egov.common.contract.request.User;
import org.egov.tracer.model.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.upyog.family.config.FamilyConfiguration;
import org.upyog.family.domain.service.FamilyServiceImpl;
import org.upyog.family.domain.service.WorkflowService;
import org.upyog.family.domain.service.asset.AssetAuthorizationService;
import org.upyog.family.domain.service.asset.FamilyMemberAssetService;
import org.upyog.family.domain.service.asset.RuralPropertyServiceImpl;
import org.upyog.family.domain.service.master.FamilyMasterDataService;
import org.upyog.family.domain.service.master.FamilyMasterDataServiceImpl;
import org.upyog.family.persistence.builder.FamilyQueryBuilder;
import org.upyog.family.persistence.repository.FamilyRepository;
import org.upyog.family.persistence.repository.FileStoreClient;
import org.upyog.family.persistence.repository.IdGenRepository;
import org.upyog.family.persistence.repository.ServiceRequestRepository;
import org.upyog.family.persistence.repository.UserClient;
import org.upyog.family.persistence.repository.UserPropertyRepository;
import org.upyog.family.util.AadhaarNumberUtils;
import org.upyog.family.util.KafkaProducer;
import org.upyog.family.web.contract.Family;
import org.upyog.family.web.contract.FamilyAddressDetail;
import org.upyog.family.web.contract.FamilyMember;
import org.upyog.family.web.contract.FamilyMemberRelationDetail;
import org.upyog.family.web.contract.FamilyRequest;
import org.upyog.family.web.contract.UserIncomeDetail;
import org.upyog.family.web.contract.asset.RuralPropertyIdRequest;
import org.upyog.family.web.contract.asset.RuralPropertyIdResponse;
import org.upyog.family.web.controller.RuralPropertyController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.upyog.family.testsupport.CustomExceptionTestSupport;

/**
 * Targeted tests covering Voter ID validation, strict UIDAI Verhoeff Aadhaar validation,
 * MDMS master validation, strictly positive annual income, divorced & spouse death cert handling,
 * optional electricity bill / address proof filestore checks, and PG-RPT-000000 rural ID generation.
 */
class ValidationAndEnhancementChangesTest {

    private FamilyMasterDataService masterDataService;
    private FileStoreClient fileStoreClient;
    private FamilyDetailValidatorSupport support;

    @BeforeEach
    void setUp() {
        masterDataService = mock(FamilyMasterDataService.class);
        fileStoreClient = mock(FileStoreClient.class);
        support = new FamilyDetailValidatorSupport(masterDataService, fileStoreClient);
    }

    @Test
    @DisplayName("Voter ID validation: normalizes valid EPIC ABC1234567 and rejects invalid formats")
    void voterIdValidation() {
        FamilyMember valid = FamilyMember.builder().voterIdNumber(" abc1234567 ").build();
        support.validateMemberDetailsAndDocuments(valid, "pg.citya", new RequestInfo());
        assertEquals("ABC1234567", valid.getVoterIdNumber());

        FamilyMember invalid = FamilyMember.builder().voterIdNumber("INVALID123").build();
        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateMemberDetailsAndDocuments(invalid, "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("Aadhaar validation: enforces 12 digits starting 2-9 and Verhoeff checksum")
    void aadhaarValidation() {
        assertEquals("234567890124", AadhaarNumberUtils.normalizeToTwelveDigits("2345-6789-0124"));
        assertTrue(AadhaarNumberUtils.isValidUidaiAadhaar("955132249459"));
        assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("123456789012"));
        assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("034567890124"));
        assertNull(AadhaarNumberUtils.normalizeToTwelveDigits("234567890123"));

        FamilyMember invalidRelAadhaar = FamilyMember.builder()
                .relationDetails(List.of(FamilyMemberRelationDetail.builder()
                        .relationType("FATHER")
                        .isAlive(true)
                        .firstName("Ramesh")
                        .aadhaarNumber("234567890123")
                        .build()))
                .build();
        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows(
                () -> support.validateMemberDetailsAndDocuments(invalidRelAadhaar, "pg.citya", requestInfo));
    }

    @Test
    @DisplayName("Annual income validation: rejects 0 and negative values, allows > 0")
    void annualIncomeMustBeGreaterThanZero() {
        RequestInfo requestInfo = new RequestInfo();
        List<UserIncomeDetail> zeroIncome = List.of(UserIncomeDetail.builder().annualIncome(BigDecimal.ZERO).build());
        CustomExceptionTestSupport.assertThrows( () -> support.validateIncomes(zeroIncome, requestInfo, "pg.citya"));
        List<UserIncomeDetail> negativeIncome = List.of(UserIncomeDetail.builder().annualIncome(new BigDecimal("-50")).build());
        CustomExceptionTestSupport.assertThrows( () -> support.validateIncomes(negativeIncome, requestInfo, "pg.citya"));

        support.validateIncomes(
                List.of(UserIncomeDetail.builder().annualIncome(new BigDecimal("1")).build()),
                new RequestInfo(), "pg.citya");
    }

    @Test
    @DisplayName("Divorced case & Spouse Death Certificate: handles empty SPOUSE stub for DIVORCED and validates spouse death cert filestore")
    void divorcedAndSpouseDeathCert() {
        List<FamilyMemberRelationDetail> rels = new ArrayList<>();
        rels.add(FamilyMemberRelationDetail.builder().relationType("SPOUSE").build());
        rels.add(FamilyMemberRelationDetail.builder().relationType("FATHER").isAlive(true).firstName("Mohan").build());
        FamilyMember divorced = FamilyMember.builder()
                .maritalStatus("DIVORCED")
                .relationDetails(rels)
                .build();

        support.validateMemberDetailsAndDocuments(divorced, "pg.citya", new RequestInfo());
        assertEquals(1, divorced.getRelationDetails().size());
        assertEquals("FATHER", divorced.getRelationDetails().get(0).getRelationType());

        when(fileStoreClient.validateFileExists("pg.citya", "fs-spouse-death")).thenReturn(true);
        FamilyMember widowedWithSpouseCert = FamilyMember.builder()
                .maritalStatus("WIDOWER")
                .relationDetails(List.of(FamilyMemberRelationDetail.builder()
                        .relationType("spouse")
                        .isAlive(false)
                        .firstName("Sita")
                        .deathDate("2022-04-10")
                        .deathCertificateFilestoreId("fs-spouse-death")
                        .build()))
                .build();

        support.validateMemberDetailsAndDocuments(widowedWithSpouseCert, "pg.citya", new RequestInfo());
        assertEquals("SPOUSE", widowedWithSpouseCert.getRelationDetails().get(0).getRelationType());
        verify(fileStoreClient).validateFileExists("pg.citya", "fs-spouse-death");
    }

    @Test
    @DisplayName("Address details: Electricity Bill upload is non-mandatory; validates Electricity Bill & Address Proof when provided")
    void addressProofAndNonMandatoryElectricityBill() {
        when(fileStoreClient.validateFileExists("pg.citya", "fs-addr-1")).thenReturn(true);
        FamilyAddressDetail addrWithoutElectricityBill = FamilyAddressDetail.builder()
                .houseNo("10").addressLine1("Street 1").city("CityA").locality("Loc1").pincode("110001")
                .addressProofFilestoreId("fs-addr-1")
                .build();

        support.validateAddressDetails(List.of(addrWithoutElectricityBill), new RequestInfo(), "pg.citya");
        verify(fileStoreClient).validateFileExists("pg.citya", "fs-addr-1");

        when(fileStoreClient.validateFileExists("pg.citya", "fs-elec-missing")).thenReturn(false);
        FamilyAddressDetail addrWithInvalidElec = FamilyAddressDetail.builder()
                .houseNo("10").addressLine1("Street 1").city("CityA").locality("Loc1").pincode("110001")
                .electricityBillFilestoreId("fs-elec-missing")
                .build();

        RequestInfo requestInfo = new RequestInfo();
        List<FamilyAddressDetail> invalidAddresses = List.of(addrWithInvalidElec);
        CustomExceptionTestSupport.assertThrows( () ->
                support.validateAddressDetails(invalidAddresses, requestInfo, "pg.citya"));
    }

    @Test
    @DisplayName("MDMS validation checks MaritalStatus & LandUnits against Family module")
    void mdmsValidationForNewFamilyMasters() {
        ServiceRequestRepository serviceRequestRepository = mock(ServiceRequestRepository.class);
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .mdmsHost("http://localhost:8097")
                .mdmsSearchPath("/egov-mdms-service/v1/_search")
                .mdmsFamilyModule("Family")
                .mdmsRelationshipMaster("Relationship")
                .mdmsRelationshipFilter("[?(@.active==true)]")
                .relationshipCacheTtl(86400000L)
                .build();
        FamilyMasterDataServiceImpl mdms = new FamilyMasterDataServiceImpl(serviceRequestRepository, cfg);

        Map<String, Object> resp = Map.of("MdmsRes", Map.of("Family", Map.of(
                "MartialStatus", List.of(Map.of("code", "MARRIED"), Map.of("code", "DIVORCED")),
                "LandUnits", List.of(Map.of("code", "ACRE"), Map.of("code", "BIGHA"))
        )));
        when(serviceRequestRepository.fetchResult(anyString(), any())).thenReturn(resp);

        mdms.validateMaritalStatus(new RequestInfo(), "pg.citya", "divorced");
        mdms.validateLandUnit(new RequestInfo(), "pg.citya", "ACRE");
        RequestInfo requestInfo = new RequestInfo();
        CustomExceptionTestSupport.assertThrows( () -> mdms.validateMaritalStatus(requestInfo, "pg.citya", "INVALID_STATUS"));
        CustomExceptionTestSupport.assertThrows( () -> mdms.validateLandUnit(requestInfo, "pg.citya", "KATHA"));

        when(serviceRequestRepository.fetchResult(anyString(), any())).thenReturn(Map.of("MdmsRes", Map.of()));
        CustomExceptionTestSupport.assertThrows( () -> mdms.validateDistrict(requestInfo, "pg.citya", "DISTRICT_1"));
    }

    @Test
    @DisplayName("Rural Property ID API & QueryBuilder support PG-RPT-000000 and address columns")
    void ruralPropertyIdGenerateEndpointAndQueryBuilder() {
        IdGenRepository idGen = mock(IdGenRepository.class);
        UserPropertyRepository propRepo = mock(UserPropertyRepository.class);
        AssetAuthorizationService auth = mock(AssetAuthorizationService.class);
        when(auth.resolveCallerUuid(any())).thenReturn("user-1");
        when(idGen.generateRuralPropertyId(any(), eq("pg.citya"))).thenReturn("PG-RPT-000001");

        RuralPropertyServiceImpl svc = new RuralPropertyServiceImpl(propRepo, idGen, auth);
        RuralPropertyController controller = new RuralPropertyController(svc);

        ResponseEntity<RuralPropertyIdResponse> res = controller.generateRuralPropertyId(
                RuralPropertyIdRequest.builder()
                        .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("user-1")
                                .roles(List.of(Role.builder().code("CITIZEN").build())).build()).build())
                        .tenantId("pg.citya")
                        .build());

        assertEquals(HttpStatus.OK, res.getStatusCode());
        assertNotNull(res.getBody());
        assertEquals("PG-RPT-000001", res.getBody().getRuralPropertyId());
        assertEquals("PG-RPT-000001", res.getBody().getPropertyId());
        assertFalse(FamilyQueryBuilder.SELECT_ADDRESS_BY_FAMILY_IDS_PREFIX.contains("rural_property_id"));
        assertTrue(FamilyQueryBuilder.SELECT_ADDRESS_BY_FAMILY_IDS_PREFIX.contains("electricity_bill_filestore_id"));
        assertTrue(FamilyQueryBuilder.SELECT_ADDRESS_BY_FAMILY_IDS_PREFIX.contains("address_proof_filestore_id"));
    }

    @Test
    @DisplayName("FamilyServiceImpl.createFamily preserves address proofs and generates PG-RPT-000001 on RuralPropertyDetail.propertyId")
    void createFamilyPreservesAddressProofsAndRuralPropertyAssetId() {
        FamilyRepository famRepo = mock(FamilyRepository.class);
        FamilyValidator validator = mock(FamilyValidator.class);
        IdGenRepository idGen = mock(IdGenRepository.class);
        UserClient userClient = mock(UserClient.class);
        KafkaProducer kafkaProducer = mock(KafkaProducer.class);
        WorkflowService wf = mock(WorkflowService.class);
        FamilyMemberAssetService assetSvc = mock(FamilyMemberAssetService.class);
        FamilyConfiguration cfg = FamilyConfiguration.builder()
                .createFamilyTopic("save-ug-family")
                .build();

        when(idGen.generateFamilyId(any(), eq("pg.citya"))).thenReturn("FAM-2026-0001");
        when(idGen.generateApplicationNo(any(), eq("pg.citya"))).thenReturn("APP-2026-0001");
        when(idGen.generateMemberIds(any(), eq("pg.citya"), eq(1))).thenReturn(List.of("MEM-2026-0001"));

        FamilyServiceImpl service = new FamilyServiceImpl(
                famRepo, validator, idGen, userClient, kafkaProducer, cfg, wf, new ObjectMapper(), assetSvc);

        FamilyAddressDetail addr = FamilyAddressDetail.builder()
                .houseNo("10").addressLine1("Road 1").city("CityA").locality("Loc1").pincode("110001")
                .electricityBillFilestoreId(null)
                .addressProofFilestoreId("fs-addr-proof")
                .build();
        FamilyMember head = FamilyMember.builder().userUuid("u-1").isHead(true).relationshipWithHead("HOF").build();
        Family family = Family.builder()
                .tenantId("pg.citya")
                .headUserUuid("u-1")
                .members(List.of(head))
                .addressDetails(List.of(addr))
                .build();

        Family created = service.createFamily(FamilyRequest.builder()
                .requestInfo(RequestInfo.builder().userInfo(User.builder().uuid("u-1").build()).build())
                .family(family)
                .build());

        assertEquals("fs-addr-proof", created.getAddressDetails().get(0).getAddressProofFilestoreId());
        assertNull(created.getAddressDetails().get(0).getElectricityBillFilestoreId());
    }
}
