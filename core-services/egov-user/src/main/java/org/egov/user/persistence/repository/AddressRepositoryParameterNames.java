package org.egov.user.persistence.repository;

/** Named-parameter and column keys for {@link AddressRepository} SQL maps. */
final class AddressRepositoryParameterNames {

    static final String ID = "id";
    static final String TYPE = "type";
    static final String ADDRESS = "address";
    static final String CITY = "city";
    static final String PINCODE = "pincode";
    static final String USER_ID = "userid";
    static final String TENANT_ID = "tenantid";
    static final String CREATED_DATE = "createddate";
    static final String CREATED_BY = "createdby";
    static final String LAST_MODIFIED_DATE = "lastmodifieddate";
    static final String LAST_MODIFIED_BY = "lastmodifiedby";
    static final String STATUS = "status";

    static final String PARAM_USER_ID = "userId";
    static final String PARAM_TENANT_ID = "tenantId";
    static final String PARAM_STATUS = "status";
    static final String PARAM_STATE_TENANT_ID = "stateTenantId";
    static final String PARAM_TENANT_PREFIX = "tenantPrefix";
    static final String PARAM_ADDRESS_ID = "addressid";

    static final String USER_UUID = "user_uuid";
    static final String ADDRESS2 = "address2";
    static final String HOUSE_NUMBER = "houseNumber";
    static final String HOUSE_NAME = "houseName";
    static final String STREET_NAME = "streetName";
    static final String LANDMARK = "landmark";
    static final String LOCALITY = "locality";
    static final String WARD = "ward";
    static final String VERSION = "version";
    static final String LATITUDE = "latitude";
    static final String LONGITUDE = "longitude";
    static final String FILESTORE_ID = "filestore_id";
    static final String ADDITIONAL_INFO = "additional_info";

    private AddressRepositoryParameterNames() {
    }
}