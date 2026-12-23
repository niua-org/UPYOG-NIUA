package org.egov.user.persistence.repository;

import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.ADDITIONAL_INFO;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.ADDRESS;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.ADDRESS2;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.CITY;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.CREATED_BY;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.CREATED_DATE;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.FILESTORE_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.HOUSE_NAME;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.HOUSE_NUMBER;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.LANDMARK;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.LAST_MODIFIED_BY;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.LAST_MODIFIED_DATE;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.LATITUDE;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.LOCALITY;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.LONGITUDE;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PARAM_ADDRESS_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PARAM_STATE_TENANT_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PARAM_STATUS;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PARAM_TENANT_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PARAM_TENANT_PREFIX;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PARAM_USER_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.PINCODE;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.STATUS;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.STREET_NAME;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.TENANT_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.TYPE;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.USER_ID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.USER_UUID;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.VERSION;
import static org.egov.user.persistence.repository.AddressRepositoryParameterNames.WARD;
import static org.springframework.util.CollectionUtils.isEmpty;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.tracer.model.CustomException;
import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.AddressSearchCriteria;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.domain.service.utils.UserConstants;
import org.egov.user.util.DateTimes;
import org.egov.user.repository.builder.AddressQueryBuilder;
import org.egov.user.repository.rowmapper.AddressRowMapper;
import org.egov.user.repository.rowmapper.AddressRowMapperV2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository layer for managing user address entities in the {@code eg_user_address} table.
 * Supports legacy and V2 CRUD operations including search, batch update, and status management.
 */
@Slf4j
@Repository
public class AddressRepository {

    public static final String GET_ADDRESS_BY_USERID = AddressQueryBuilder.GET_ADDRESS_BY_USERID;
    public static final String INSERT_ADDRESS_BYUSERID = AddressQueryBuilder.INSERT_ADDRESS_BYUSERID;
    public static final String SELECT_NEXT_SEQUENCE = AddressQueryBuilder.SELECT_NEXT_SEQUENCE;
    public static final String DELETE_ADDRESSES = AddressQueryBuilder.DELETE_ADDRESSES;
    public static final String DELETE_ADDRESS = AddressQueryBuilder.DELETE_ADDRESS_BY_ID;
    public static final String UPDATE_ADDRESS_BYIDAND_TENANTID = AddressQueryBuilder.UPDATE_ADDRESS_BYIDAND_TENANTID;
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private JdbcTemplate jdbcTemplate;
    private AddressQueryBuilder addressQueryBuilder;
    private ObjectMapper objectMapper;

    @Autowired
    public AddressRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate, JdbcTemplate jdbcTemplate,
                             AddressQueryBuilder addressQueryBuilder, ObjectMapper objectMapper) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.addressQueryBuilder = addressQueryBuilder;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    /**
     * api will create the address for particular userId and tenantId.
     *
     * @param address
     * @param userId
     * @param tenantId
     * @return
     */
    public Address create(Address address, Long userId, String tenantId) {
        Map<String, Object> addressInputs = new HashMap<>();

        addressInputs.put(ID, getNextSequence());
        addressInputs.put(TYPE, address.getType().toString());
        addressInputs.put(ADDRESS, address.getAddress());
        addressInputs.put(CITY, address.getCity());
        addressInputs.put(PINCODE, address.getPinCode());
        addressInputs.put(USER_ID, userId);
        addressInputs.put(TENANT_ID, tenantId);
        addressInputs.put(CREATED_DATE, DateTimes.nowAsLegacyDate());
        addressInputs.put(LAST_MODIFIED_DATE, DateTimes.nowAsLegacyDate());
        addressInputs.put(CREATED_BY, userId);
        addressInputs.put(LAST_MODIFIED_BY, address.getUserId());
        String status = StringUtils.isNotBlank(address.getStatus())
                ? address.getStatus().trim().toLowerCase()
                : UserConstants.ADDRESS_ACTIVE_STATUS;
        addressInputs.put(STATUS, status); // Set status to active (always lowercase)
        address.setStatus(status);

        namedParameterJdbcTemplate.update(INSERT_ADDRESS_BYUSERID, addressInputs);
        return address;
    }

    /**
     * api will give the next sequence generator for user-address.
     *
     * @return
     */
    private Long getNextSequence() {
        return jdbcTemplate.queryForObject(SELECT_NEXT_SEQUENCE, Long.class);
    }

    /**
     * api will update the address based on userId and tenantId
     *
     * @param domainAddresses
     * @param userId
     * @param tenantId
     */
    public void update(List<Address> domainAddresses, Long userId, String tenantId) {

        final Map<String, Object> queryParams = new HashMap<>();
        queryParams.put(PARAM_USER_ID, userId);
        queryParams.put(PARAM_TENANT_ID, tenantId);
        queryParams.put(PARAM_STATUS, UserConstants.ADDRESS_ACTIVE_STATUS);

        List<Address> entityAddresses = namedParameterJdbcTemplate.query(GET_ADDRESS_BY_USERID, queryParams,
                new AddressRowMapper());

        if (isEmpty(domainAddresses) && isEmpty(entityAddresses)) {
            return;
        }

        conditionallyDeleteAllAddresses(domainAddresses, entityAddresses);
        deleteRemovedAddresses(domainAddresses, entityAddresses);
        createNewAddresses(domainAddresses, entityAddresses, userId, tenantId);
        updateAddresses(domainAddresses, entityAddresses, userId);
    }

    /**
     * api will fetch the user address by userId And tenantId
     *
     * @param userId
     * @param tenantId
     * @return
     */
    public List<Address> find(Long userId, String tenantId) {

        final Map<String, Object> queryParams = new HashMap<>();
        queryParams.put(PARAM_USER_ID, userId);
        queryParams.put(STATUS, UserConstants.ADDRESS_ACTIVE_STATUS);
        StringBuilder query = new StringBuilder(AddressQueryBuilder.GET_ADDRESS_BY_USERID_AND_STATUS);
        if (StringUtils.isNotBlank(tenantId)) {
            if (tenantId.contains(".")) {
                queryParams.put(PARAM_TENANT_ID, tenantId);
                queryParams.put(PARAM_STATE_TENANT_ID, tenantId.split("\\.")[0]);
                query.append(" and (tenantid = :tenantId or tenantid = :stateTenantId)");
            } else {
                queryParams.put(PARAM_TENANT_ID, tenantId);
                queryParams.put(PARAM_TENANT_PREFIX, tenantId + ".%");
                query.append(" and (tenantid = :tenantId or tenantid like :tenantPrefix)");
            }
        }

        return namedParameterJdbcTemplate.query(query.toString(), queryParams,
                new AddressRowMapper());
    }

    /**
     * api will update the user addresses.
     *
     * @param domainAddresses
     * @param entityAddresses
     * @param userId
     */
    private void updateAddresses(List<Address> domainAddresses, List<Address> entityAddresses, Long userId) {
        Map<String, Address> typeToEntityAddressMap = toMap(entityAddresses);
        domainAddresses.forEach(address -> updateAddress(typeToEntityAddressMap, address, userId));
    }


    /**
     * update the address for particular userId
     *
     * @param typeToEntityAddressMap
     * @param address
     * @param userId
     */
    private void updateAddress(Map<String, Address> typeToEntityAddressMap, Address address, Long userId) {
        final Address matchingEntityAddress = typeToEntityAddressMap.getOrDefault(address.getType().name(), null);

        if (matchingEntityAddress == null) {
            return;
        }
        Map<String, Object> addressInputs = new HashMap<>();

        addressInputs.put(ADDRESS, address.getAddress());
        addressInputs.put(TYPE, address.getType().toString());
        addressInputs.put(CITY, address.getCity());
        addressInputs.put(PINCODE, address.getPinCode());
        addressInputs.put(USER_ID, userId);
        addressInputs.put(TENANT_ID, matchingEntityAddress.getTenantId());
        addressInputs.put(LAST_MODIFIED_DATE, DateTimes.nowAsLegacyDate());
        addressInputs.put(LAST_MODIFIED_BY, userId);

        namedParameterJdbcTemplate.update(UPDATE_ADDRESS_BYIDAND_TENANTID, addressInputs);
    }

    private Map<String, Address> toMap(List<Address> entityAddresses) {
        return entityAddresses.stream().collect(Collectors.toMap(Address::getAddressType, address -> address));
    }

    private void conditionallyDeleteAllAddresses(List<Address> domainAddresses, List<Address> entityAddresses) {
        if (domainAddresses == null) {
            deleteEntityAddresses(entityAddresses);
        }
    }

    private void deleteEntityAddresses(List<Address> entityAddresses) {

        List<Long> ids = entityAddresses.parallelStream().map(Address::getId).toList();
        final Map<String, Object> adressInputs = new HashMap<>();
        adressInputs.put(ID, ids);
        if (!ids.isEmpty()) {
            namedParameterJdbcTemplate.update(DELETE_ADDRESSES, adressInputs);
        }
    }

    private void deleteEntityAddress(Address adress) {

        final Map<String, Object> adressInputs = new HashMap<>();
        adressInputs.put(ID, adress.getId());
        namedParameterJdbcTemplate.update(DELETE_ADDRESS, adressInputs);
    }

    private void deleteRemovedAddresses(List<Address> domainAddresses,
                                        List<Address> entityAddresses) {
        final List<String> addressTypesToRetain = getAddressTypesToRetain(domainAddresses);
        entityAddresses.stream().filter(address -> !addressTypesToRetain.contains(address.getType().name()))
                .forEach(this::deleteEntityAddress);
    }

    private void createNewAddresses(List<Address> domainAddresses, List<Address> entityAddresses, Long userId,
                                    String tenantId) {
        final List<AddressType> addressTypesToCreate = getAddressTypesToCreate(domainAddresses, entityAddresses);
        domainAddresses.stream().filter(address -> addressTypesToCreate.contains(address.getType()))
                .forEach(address -> {
                    String addrTenantId = StringUtils.isNotBlank(address.getTenantId())
                            ? address.getTenantId()
                            : tenantId;
                    create(address, userId, addrTenantId);
                });
    }

    private List<String> getAddressTypesToRetain(List<Address> domainAddresses) {
        return domainAddresses.stream().map(address -> address.getType().name()).toList();
    }

    private List<AddressType> getAddressTypesToCreate(List<Address> domainAddresses, List<Address> entityAddresses) {
        final List<String> entityAddressTypes = entityAddresses.stream().map(Address::getAddressType)
                .toList();

        return domainAddresses.stream().filter(address -> !entityAddressTypes.contains(address.getType().name()))
                .map(Address::getType).toList();
    }

    /**
     * Creates a new address record (v2) for the specified user. The userId is determined by the provided UUID.
     *
     * @param address  the Address object containing the address details to be saved
     * @param userId   the numeric user ID corresponding to the provided UUID
     * @param tenantId the tenant identifier
     * @return the created Address object as returned by the repository after insertion
     * @throws DuplicateKeyException if an address with the same unique constraints already exists
     */
    public Address createAddressV2(Address address, Long userId, String tenantId) {
        Map<String, Object> addressInputs = new HashMap<>();
        Long addressId = getNextSequence();  // Generate the next unique address ID from the sequence
        addressInputs.put(ID, addressId);
        addressInputs.put(TYPE, address.getType().toString());
        addressInputs.put(ADDRESS, address.getAddress());
        addressInputs.put(CITY, address.getCity());
        addressInputs.put(PINCODE, address.getPinCode());
        String userUuid = address.getUserUuid();
        if (StringUtils.isBlank(userUuid) && userId != null) {
            try {
                userUuid = jdbcTemplate.queryForObject(AddressQueryBuilder.SELECT_USER_UUID_BY_USER_ID, String.class, userId);
            } catch (DataAccessException e) {
                log.debug("User UUID not resolvable via id: {} ({})", userId, e.getMessage());
            }
        }
        addressInputs.put(USER_ID, userId);
        addressInputs.put(USER_UUID, userUuid);
        addressInputs.put(TENANT_ID, tenantId);
        addressInputs.put(CREATED_DATE, DateTimes.nowAsLegacyDate());
        addressInputs.put(LAST_MODIFIED_DATE, DateTimes.nowAsLegacyDate());
        addressInputs.put(CREATED_BY, userId);
        addressInputs.put(LAST_MODIFIED_BY, address.getLastModifiedBy() != null ? address.getLastModifiedBy() : userId);
        // New fields for v2 insert: additional address details
        addressInputs.put(ADDRESS2, address.getAddress2());
        addressInputs.put(HOUSE_NUMBER, address.getHouseNumber());
        addressInputs.put(HOUSE_NAME, address.getHouseName());
        addressInputs.put(STREET_NAME, address.getStreetName());
        addressInputs.put(LANDMARK, address.getLandmark());
        addressInputs.put(LOCALITY, address.getLocality());
        addressInputs.put(WARD, address.getWard());
        String status = StringUtils.isNotBlank(address.getStatus())
                ? address.getStatus().trim().toLowerCase()
                : UserConstants.ADDRESS_ACTIVE_STATUS;
        addressInputs.put(STATUS, status); // Always lowercase status
        addressInputs.put(VERSION, address.getVersion() != null ? address.getVersion() : 0L);
        addressInputs.put(LATITUDE, address.getLatitude());
        addressInputs.put(LONGITUDE, address.getLongitude());
        addressInputs.put(FILESTORE_ID, address.getFilestoreId());
        addressInputs.put(ADDITIONAL_INFO, serializeJson(address.getAdditionalInfo()));

        try {
            String query = AddressQueryBuilder.INSERT_ADDRESS_BYUSERID_V2;
            namedParameterJdbcTemplate.update(query, addressInputs);
        } catch (DuplicateKeyException e) {
            throw new DuplicateKeyException("Address already exists for user with type: " + address.getType());
        } catch (DataIntegrityViolationException e) {
            // Handle foreign key constraint violation specifically
            if (e.getMessage() != null && e.getMessage().contains("eg_user_address_user_fkey")) {
                String identifier = StringUtils.isNotBlank(address.getUserUuid()) ? address.getUserUuid() : String.valueOf(userId);
                throw new IllegalArgumentException("User not found: Cannot add address for non-existent user with UUID '" + identifier + "' and tenantId '" + tenantId + "'");
            }
            throw new IllegalStateException("Data integrity violation while creating address: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new IllegalStateException("Unexpected error while creating address: " + e.getMessage(), e);
        }
        address.setUserId(userId);
        address.setUserUuid(userUuid);
        address.setId(addressId);
        address.setTenantId(tenantId);
        address.setStatus(status);
        return address;
    }

    /**
     * Updates the status of an address based on the provided addressId.
     *
     * @param addressId     the unique identifier of the address to be updated
     * @param userId        the ID of the user performing the update (for auditing purposes)
     * @param addressStatus the new status to apply (e.g. active, inactive)
     */
    public void updateAddressV2(Long addressId, Long userId, String addressStatus ) {
        final Map<String, Object> params = new HashMap<>();
        String sanitizedStatus = StringUtils.isNotBlank(addressStatus)
                ? addressStatus.trim().toLowerCase()
                : UserConstants.ADDRESS_ACTIVE_STATUS;
        params.put(PARAM_ADDRESS_ID, addressId);
        params.put(STATUS, sanitizedStatus);
        params.put(LAST_MODIFIED_DATE, DateTimes.nowAsLegacyDate());
        params.put(LAST_MODIFIED_BY, userId);
        String query = AddressQueryBuilder.UPDATE_ADDRESS_STATUS;
        namedParameterJdbcTemplate.update(query, params);
    }

    /**
     * Updates all details of an existing address in place by its ID.
     *
     * @param address   the {@link Address} containing updated field values
     * @param addressId the ID of the address record to update
     * @param userId    the ID of the user performing the modification
     * @param tenantId  the tenant identifier
     * @return updated {@link Address} instance
     */
    public Address updateAddressDetailsV2(Address address, Long addressId, Long userId, String tenantId) {
        final Map<String, Object> params = new HashMap<>();
        String status = StringUtils.isNotBlank(address.getStatus())
                ? address.getStatus().trim().toLowerCase()
                : UserConstants.ADDRESS_ACTIVE_STATUS;

        params.put(ID, addressId);
        params.put(TYPE, address.getType() != null ? address.getType().name() : AddressType.PERMANENT.name());
        params.put(ADDRESS, address.getAddress());
        params.put(CITY, address.getCity());
        params.put(PINCODE, address.getPinCode());
        params.put(TENANT_ID, tenantId);
        params.put(ADDRESS2, address.getAddress2());
        params.put(HOUSE_NUMBER, address.getHouseNumber());
        params.put(HOUSE_NAME, address.getHouseName());
        params.put(STREET_NAME, address.getStreetName());
        params.put(LANDMARK, address.getLandmark());
        params.put(LOCALITY, address.getLocality());
        params.put(WARD, address.getWard());
        params.put(STATUS, status);
        params.put(LATITUDE, address.getLatitude());
        params.put(LONGITUDE, address.getLongitude());
        params.put(FILESTORE_ID, address.getFilestoreId());
        params.put(ADDITIONAL_INFO, serializeJson(address.getAdditionalInfo()));
        params.put(LAST_MODIFIED_DATE, DateTimes.nowAsLegacyDate());
        params.put(LAST_MODIFIED_BY, userId);

        namedParameterJdbcTemplate.update(AddressQueryBuilder.UPDATE_ADDRESS_BY_ID_V2, params);

        address.setId(addressId);
        address.setTenantId(tenantId);
        address.setStatus(status);
        return address;
    }

    /**
     * Searches address records based on {@link AddressSearchCriteria}.
     *
     * @param addressSearchCriteria criteria for filtering addresses
     * @return list of matching {@link Address} records
     */
    public List<Address> getAddressV2(AddressSearchCriteria addressSearchCriteria) {

        final List<Object> preparedStatementValues = new ArrayList<>();
        String queryStr = addressQueryBuilder.getAddressQuery(addressSearchCriteria, preparedStatementValues);
        // Add debug logging for the query AND prepared statement values
        log.debug("Query: {}", queryStr);
        log.debug("Prepared Statement Values: {}", preparedStatementValues);

        return jdbcTemplate.query(queryStr, new AddressRowMapperV2(objectMapper), preparedStatementValues.toArray());
    }

    /**
     * Updates address records: marks old ones inactive and creates new ones if address details differ.
     *
     * @param addresses List of addresses from payload
     * @param userId User ID
     * @param tenantId Tenant ID
     */
    public void updateExistingAddressesV2(List<Address> addresses, Long userId, String tenantId) {
        if (addresses == null || addresses.isEmpty()) {
            return;
        }

        AddressSearchCriteria criteria = AddressSearchCriteria.builder()
                .userId(userId)
                .tenantId(tenantId)
                .status(UserConstants.ADDRESS_ACTIVE_STATUS)
                .build();
        List<Address> dbAddresses = getAddressV2(criteria);
        Map<String, Address> dbAddressMap = dbAddresses.stream()
                .filter(a -> a.getType() != null)
                .collect(Collectors.toMap(a -> a.getType().name(), a -> a, (a, b) -> a));
        for (Address payloadAddress : addresses) {
            if (payloadAddress == null || payloadAddress.getType() == null) {
                continue;
            }

            String addressType = payloadAddress.getType().name();
            Address dbAddress = dbAddressMap.get(addressType);

            if (dbAddress != null && payloadAddress.getAdditionalInfo() == null) {
                payloadAddress.setAdditionalInfo(dbAddress.getAdditionalInfo());
            }

            if (dbAddress != null && !isAddressSame(payloadAddress, dbAddress)) {
                updateAddressV2(dbAddress.getId(), userId, UserConstants.ADDRESS_INACTIVE_STATUS);
                log.info("Address of type {} for user {} marked as inactive due to change.", addressType, userId);
                String addrTenantId = StringUtils.isNotBlank(payloadAddress.getTenantId())
                        ? payloadAddress.getTenantId()
                        : tenantId;
                createAddressV2(payloadAddress, userId, addrTenantId);
            } else if (dbAddress == null) {
                String addrTenantId = StringUtils.isNotBlank(payloadAddress.getTenantId())
                        ? payloadAddress.getTenantId()
                        : tenantId;
                createAddressV2(payloadAddress, userId, addrTenantId);
            }
        }
    }

    /**
     * Compares all relevant address fields between incoming payload and existing DB record
     * to determine if any address attributes were modified.
     *
     * @param a1 first address object (e.g. payload address)
     * @param a2 second address object (e.g. database address)
     * @return true if all significant fields match, false otherwise
     */
    private boolean isAddressSame(Address a1, Address a2) {
        if (a1 == null || a2 == null) return false;
        // Compare all address fields to determine if they are the same, if any field differs, return false
        return Objects.equals(a1.getAddress(), a2.getAddress()) &&
                Objects.equals(a1.getAddress2(), a2.getAddress2()) &&
                Objects.equals(a1.getHouseNumber(), a2.getHouseNumber()) &&
                Objects.equals(a1.getHouseName(), a2.getHouseName()) &&
                Objects.equals(a1.getStreetName(), a2.getStreetName()) &&
                Objects.equals(a1.getLandmark(), a2.getLandmark()) &&
                Objects.equals(a1.getLocality(), a2.getLocality()) &&
                Objects.equals(a1.getPinCode(), a2.getPinCode()) &&
                Objects.equals(a1.getCity(), a2.getCity()) &&
                Objects.equals(a1.getType(), a2.getType()) &&
                Objects.equals(a1.getTenantId(), a2.getTenantId()) &&
                Objects.equals(a1.getAdditionalInfo(), a2.getAdditionalInfo());
    }

    private String serializeJson(Object obj) {
        if (obj == null) {
            return null;
        }
        Address.validateAdditionalInfo(obj);
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.error("[ADDRESS-REPO] Could not serialize additionalInfo: {}", e.getMessage());
            throw new CustomException("INVALID_ADDITIONAL_INFO", "Invalid additionalInfo payload: " + e.getMessage());
        }
    }

}