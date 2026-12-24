package org.egov.user.domain.service.address;

import org.egov.common.contract.request.RequestInfo;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.AddressSearchCriteria;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.domain.service.utils.EncryptionDecryptionUtil;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.persistence.repository.AddressRepository;
import org.egov.user.persistence.repository.UserRepository;
import org.egov.user.web.contract.AddressRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AddressServiceImplTest {

    @Mock
    private AddressRepository addressRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EncryptionDecryptionUtil encryptionDecryptionUtil;

    private AddressServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        service = new AddressServiceImpl(addressRepository, userRepository, encryptionDecryptionUtil, null);
        lenient().when(encryptionDecryptionUtil.encryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(encryptionDecryptionUtil.decryptObject(any(Address.class), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), eq(null)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(encryptionDecryptionUtil.decryptObject(any(List.class), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), eq(null)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createAddress_nullRequest_throwsInvalidAddressRequest() {
        assertThatThrownBy(() -> service.createAddress(null))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(UserConstants.ERROR_INVALID_ADDRESS_REQUEST);
    }

    @Test
    void searchAddress_nullCriteria_throwsInvalidSearchCriteria() {
        assertThatThrownBy(() -> service.searchAddress(null, RequestInfo.builder().build()))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(UserConstants.ERROR_INVALID_SEARCH_CRITERIA);
    }

    @Test
    void createAddress_validRequest_persistsAndReturnsDecryptedAddress() {
        Address address = validAddress();
        AddressRequest request = AddressRequest.builder()
                .uuid("citizen-uuid")
                .requestInfo(RequestInfo.builder().build())
                .address(address)
                .build();

        when(userRepository.getUserIdByUuid("citizen-uuid")).thenReturn(42L);
        when(userRepository.getTenantIdByUserId(42L)).thenReturn("pb.amritsar");
        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(Collections.emptyList());
        when(addressRepository.createAddressV2(any(Address.class), eq(42L), eq("pb.amritsar")))
                .thenAnswer(inv -> {
                    Address saved = inv.getArgument(0);
                    saved.setId(99L);
                    return saved;
                });

        Address result = service.createAddress(request);

        assertThat(result.getId()).isEqualTo(99L);
        assertThat(result.getUserUuid()).isEqualTo("citizen-uuid");
        assertThat(result.getAddress()).contains("Flat 402");
        verify(addressRepository).createAddressV2(any(Address.class), eq(42L), eq("pb.amritsar"));
    }

    @Test
    void createAddress_duplicateActiveAddress_throwsDuplicateError() {
        Address address = validAddress();
        AddressRequest request = AddressRequest.builder()
                .uuid("citizen-uuid")
                .requestInfo(RequestInfo.builder().build())
                .address(address)
                .build();
        Address existing = validAddress();
        existing.setId(1L);
        existing.setUserId(42L);

        when(userRepository.getUserIdByUuid("citizen-uuid")).thenReturn(42L);
        when(userRepository.getTenantIdByUserId(42L)).thenReturn("pb.amritsar");
        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existing));

        assertThatThrownBy(() -> service.createAddress(request))
                .isInstanceOf(CustomException.class)
                .extracting(ex -> ((CustomException) ex).getCode())
                .isEqualTo(UserConstants.ERROR_DUPLICATE_ADDRESS);
    }

    @Test
    void createAddress_missingAddressProof_succeedsWithoutFilestoreId() {
        Address address = validAddress();
        address.setFilestoreId(null);
        AddressRequest request = AddressRequest.builder()
                .uuid("citizen-uuid")
                .requestInfo(RequestInfo.builder().build())
                .address(address)
                .build();

        when(userRepository.getUserIdByUuid("citizen-uuid")).thenReturn(42L);
        when(userRepository.getTenantIdByUserId(42L)).thenReturn("pb.amritsar");
        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(Collections.emptyList());
        when(addressRepository.createAddressV2(any(Address.class), eq(42L), eq("pb.amritsar")))
                .thenAnswer(inv -> {
                    Address saved = inv.getArgument(0);
                    saved.setId(101L);
                    return saved;
                });

        Address result = service.createAddress(request);

        assertThat(result.getId()).isEqualTo(101L);
        assertThat(result.getFilestoreId()).isNull();
        verify(addressRepository).createAddressV2(any(Address.class), eq(42L), eq("pb.amritsar"));
    }

    @Test
    void searchAddress_whenCriteriaUserUuidSet_fillsBlankUserUuidsFromCriteria() throws Exception {
        AddressSearchCriteria criteria = AddressSearchCriteria.builder()
                .userUuid("uuid-criteria")
                .tenantId("pb.amritsar")
                .build();
        Address blankUuidAddr = Address.builder().id(1L).userId(10L).build();
        Address existingUuidAddr = Address.builder().id(2L).userId(10L).userUuid("uuid-existing").build();

        when(userRepository.getUserIdByUuid("uuid-criteria")).thenReturn(10L);
        when(addressRepository.getAddressV2(criteria)).thenReturn(List.of(blankUuidAddr, existingUuidAddr));
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));

        List<Address> result = service.searchAddress(criteria, new RequestInfo());

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getUserUuid()).isEqualTo("uuid-criteria");
        assertThat(result.get(1).getUserUuid()).isEqualTo("uuid-existing");
        verify(userRepository, never()).getUuidsByUserIds(anyList());
    }

    @Test
    void searchAddress_whenCriteriaUserUuidBlank_resolvesMissingUuidsInBulk() throws Exception {
        AddressSearchCriteria criteria = AddressSearchCriteria.builder()
                .tenantId("pb.amritsar")
                .build();
        Address addr1 = Address.builder().id(1L).userId(10L).build();
        Address addr2 = Address.builder().id(2L).userId(20L).build();
        Address addr3 = Address.builder().id(3L).userId(30L).userUuid("uuid-30").build();

        when(addressRepository.getAddressV2(criteria)).thenReturn(List.of(addr1, addr2, addr3));
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.getUuidsByUserIds(List.of(10L, 20L)))
                .thenReturn(Map.of(10L, "uuid-10", 20L, "uuid-20"));

        List<Address> result = service.searchAddress(criteria, new RequestInfo());

        assertThat(result).hasSize(3);
        assertThat(result.get(0).getUserUuid()).isEqualTo("uuid-10");
        assertThat(result.get(1).getUserUuid()).isEqualTo("uuid-20");
        assertThat(result.get(2).getUserUuid()).isEqualTo("uuid-30");
        verify(userRepository).getUuidsByUserIds(List.of(10L, 20L));
    }

    @Test
    void searchAddress_whenIdsNotFoundInEgUser_leavesUuidNull() throws Exception {
        AddressSearchCriteria criteria = AddressSearchCriteria.builder()
                .tenantId("pb.amritsar")
                .build();
        Address addr = Address.builder().id(1L).userId(99L).build();

        when(addressRepository.getAddressV2(criteria)).thenReturn(List.of(addr));
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.getUuidsByUserIds(List.of(99L))).thenReturn(Collections.emptyMap());

        List<Address> result = service.searchAddress(criteria, new RequestInfo());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getUserUuid()).isNull();
    }

    @Test
    void updateAddress_whenOnlyAdditionalInfoChanges_persistsNewVersion() throws Exception {
        Address existing = validAddress();
        existing.setId(50L);
        existing.setUserId(10L);
        existing.setUserUuid("citizen-uuid");
        existing.setVersion(0L);
        existing.setAdditionalInfo(Map.of("wing", "A"));

        Address incoming = validAddress();
        incoming.setId(50L);
        incoming.setAdditionalInfo(Map.of("wing", "B"));

        Address saved = validAddress();
        saved.setId(51L);
        saved.setUserId(10L);
        saved.setUserUuid("citizen-uuid");
        saved.setVersion(1L);
        saved.setAdditionalInfo(Map.of("wing", "B"));

        AddressRequest request = AddressRequest.builder()
                .requestInfo(new RequestInfo())
                .uuid("citizen-uuid")
                .address(incoming)
                .build();

        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existing));
        when(userRepository.getTenantIdByUserId(10L)).thenReturn("pb.amritsar");
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(encryptionDecryptionUtil.encryptObject(any(Address.class), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(addressRepository.createAddressV2(any(Address.class), eq(10L), eq("pb.amritsar"))).thenReturn(saved);

        Address result = service.updateAddress(request);

        assertThat(result.getId()).isEqualTo(51L);
        assertThat(result.getVersion()).isEqualTo(1L);
        assertThat(result.getAdditionalInfo()).isEqualTo(Map.of("wing", "B"));
        verify(addressRepository).updateAddressV2(50L, 10L, UserConstants.ADDRESS_INACTIVE_STATUS);
    }

    @Test
    void updateAddress_whenAdditionalInfoOmittedAndOtherFieldChanges_preservesExistingAdditionalInfo() throws Exception {
        Address existing = validAddress();
        existing.setId(50L);
        existing.setUserId(10L);
        existing.setUserUuid("citizen-uuid");
        existing.setVersion(0L);
        existing.setAdditionalInfo(Map.of("wing", "A"));

        Address incoming = validAddress();
        incoming.setId(50L);
        incoming.setLandmark("Near New Park");
        incoming.setAdditionalInfo(null);

        Address saved = validAddress();
        saved.setId(51L);
        saved.setUserId(10L);
        saved.setUserUuid("citizen-uuid");
        saved.setVersion(1L);
        saved.setLandmark("Near New Park");
        saved.setAdditionalInfo(Map.of("wing", "A"));

        AddressRequest request = AddressRequest.builder()
                .requestInfo(new RequestInfo())
                .uuid("citizen-uuid")
                .address(incoming)
                .build();

        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existing));
        when(userRepository.getTenantIdByUserId(10L)).thenReturn("pb.amritsar");
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(encryptionDecryptionUtil.encryptObject(any(Address.class), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(addressRepository.createAddressV2(any(Address.class), eq(10L), eq("pb.amritsar"))).thenReturn(saved);

        Address result = service.updateAddress(request);

        assertThat(result.getAdditionalInfo()).isEqualTo(Map.of("wing", "A"));
        verify(addressRepository).createAddressV2(
                org.mockito.ArgumentMatchers.argThat(addr -> Map.of("wing", "A").equals(addr.getAdditionalInfo())),
                eq(10L),
                eq("pb.amritsar"));
    }

    @Test
    void updateAddress_whenAdditionalInfoOmittedAndAllFieldsUnchanged_rejectsAsDuplicate() throws Exception {
        Address existing = validAddress();
        existing.setId(50L);
        existing.setUserId(10L);
        existing.setUserUuid("citizen-uuid");
        existing.setVersion(0L);
        existing.setAdditionalInfo(Map.of("wing", "A"));

        Address incoming = validAddress();
        incoming.setId(50L);
        incoming.setAdditionalInfo(null);

        AddressRequest request = AddressRequest.builder()
                .requestInfo(new RequestInfo())
                .uuid("citizen-uuid")
                .address(incoming)
                .build();

        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existing));
        when(userRepository.getTenantIdByUserId(10L)).thenReturn("pb.amritsar");
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.updateAddress(request))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", UserConstants.ERROR_DUPLICATE_ADDRESS);

        verify(addressRepository, never()).updateAddressV2(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString());
        verify(addressRepository, never()).createAddressV2(any(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void updateAddress_whenAdditionalInfoIsEmptyMap_clearsStoredMetadata() throws Exception {
        Address existing = validAddress();
        existing.setId(50L);
        existing.setUserId(10L);
        existing.setUserUuid("citizen-uuid");
        existing.setVersion(0L);
        existing.setAdditionalInfo(Map.of("wing", "A"));

        Address incoming = validAddress();
        incoming.setId(50L);
        incoming.setAdditionalInfo(Collections.emptyMap());

        Address saved = validAddress();
        saved.setId(51L);
        saved.setUserId(10L);
        saved.setUserUuid("citizen-uuid");
        saved.setVersion(1L);
        saved.setAdditionalInfo(Collections.emptyMap());

        AddressRequest request = AddressRequest.builder()
                .requestInfo(new RequestInfo())
                .uuid("citizen-uuid")
                .address(incoming)
                .build();

        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existing));
        when(userRepository.getTenantIdByUserId(10L)).thenReturn("pb.amritsar");
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(encryptionDecryptionUtil.encryptObject(any(Address.class), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(addressRepository.createAddressV2(any(Address.class), eq(10L), eq("pb.amritsar"))).thenReturn(saved);

        Address result = service.updateAddress(request);

        assertThat(result.getAdditionalInfo()).isEqualTo(Collections.emptyMap());
        verify(addressRepository).createAddressV2(
                org.mockito.ArgumentMatchers.argThat(addr -> Collections.emptyMap().equals(addr.getAdditionalInfo())),
                eq(10L),
                eq("pb.amritsar"));
    }

    @Test
    void createAddress_whenReplacingPermanentAndAdditionalInfoOmitted_preservesExistingAdditionalInfo() throws Exception {
        Address existingPermanent = validAddress();
        existingPermanent.setId(40L);
        existingPermanent.setUserId(10L);
        existingPermanent.setType(AddressType.PERMANENT);
        existingPermanent.setAddressType("PERMANENT");
        existingPermanent.setAdditionalInfo(Map.of("wing", "A"));

        Address incoming = validAddress();
        incoming.setType(AddressType.PERMANENT);
        incoming.setAddressType("PERMANENT");
        incoming.setHouseNumber("Flat 505");
        incoming.setAdditionalInfo(null);

        Address saved = validAddress();
        saved.setId(41L);
        saved.setUserId(10L);
        saved.setUserUuid("citizen-uuid");
        saved.setType(AddressType.PERMANENT);
        saved.setAddressType("PERMANENT");
        saved.setHouseNumber("Flat 505");
        saved.setAdditionalInfo(Map.of("wing", "A"));

        AddressRequest request = AddressRequest.builder()
                .requestInfo(new RequestInfo())
                .uuid("citizen-uuid")
                .address(incoming)
                .build();

        when(userRepository.getUserIdByUuid("citizen-uuid")).thenReturn(10L);
        when(userRepository.getTenantIdByUserId(10L)).thenReturn("pb.amritsar");
        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existingPermanent));
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(encryptionDecryptionUtil.encryptObject(any(Address.class), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(addressRepository.createAddressV2(any(Address.class), eq(10L), eq("pb.amritsar"))).thenReturn(saved);

        Address result = service.createAddress(request);

        assertThat(result.getAdditionalInfo()).isEqualTo(Map.of("wing", "A"));
        verify(addressRepository).updateAddressV2(40L, 10L, UserConstants.ADDRESS_INACTIVE_STATUS);
        verify(addressRepository).createAddressV2(
                org.mockito.ArgumentMatchers.argThat(addr -> Map.of("wing", "A").equals(addr.getAdditionalInfo())),
                eq(10L),
                eq("pb.amritsar"));
    }

    @Test
    void createAddress_whenIdenticalPermanentAndAdditionalInfoOmitted_rejectsAsDuplicate() throws Exception {
        Address existingPermanent = validAddress();
        existingPermanent.setId(40L);
        existingPermanent.setUserId(10L);
        existingPermanent.setType(AddressType.PERMANENT);
        existingPermanent.setAddressType("PERMANENT");
        existingPermanent.setAdditionalInfo(Map.of("wing", "A"));

        Address incoming = validAddress();
        incoming.setType(AddressType.PERMANENT);
        incoming.setAddressType("PERMANENT");
        incoming.setAdditionalInfo(null);

        AddressRequest request = AddressRequest.builder()
                .requestInfo(new RequestInfo())
                .uuid("citizen-uuid")
                .address(incoming)
                .build();

        when(userRepository.getUserIdByUuid("citizen-uuid")).thenReturn(10L);
        when(userRepository.getTenantIdByUserId(10L)).thenReturn("pb.amritsar");
        when(addressRepository.getAddressV2(any(AddressSearchCriteria.class))).thenReturn(List.of(existingPermanent));
        when(encryptionDecryptionUtil.decryptObject(any(), eq(UserConstants.USER_ADDRESS_ENCRYPTION_KEY), eq(Address.class), any()))
                .thenAnswer(inv -> inv.getArgument(0));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.createAddress(request))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("code", UserConstants.ERROR_DUPLICATE_ADDRESS);

        verify(addressRepository, never()).updateAddressV2(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString());
        verify(addressRepository, never()).createAddressV2(any(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyString());
    }

    private static Address validAddress() {
        return Address.builder()
                .city("Amritsar")
                .locality("Model Town")
                .streetName("Mall Road")
                .houseNumber("Flat 402")
                .landmark("Near Golden Temple")
                .pinCode("143001")
                .filestoreId("filestore-addr-proof-001")
                .type(AddressType.CORRESPONDENCE)
                .addressType("CORRESPONDENCE")
                .tenantId("pb.amritsar")
                .build();
    }
}
