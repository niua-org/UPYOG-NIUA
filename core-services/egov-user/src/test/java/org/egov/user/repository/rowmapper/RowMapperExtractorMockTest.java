package org.egov.user.repository.rowmapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.egov.user.domain.model.Address;
import org.egov.user.domain.model.Role;
import org.egov.user.domain.model.User;
import org.egov.user.domain.model.enums.AddressType;
import org.egov.user.domain.model.enums.BloodGroup;
import org.egov.user.domain.model.enums.Gender;
import org.egov.user.domain.model.enums.GuardianRelation;
import org.egov.user.domain.model.enums.UserType;
import org.egov.user.testsupport.MockResultSetSupport;
import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

class RowMapperExtractorMockTest {

    @Test
    void userRowMapper_mapsEnumsAndOptionalColumns() throws SQLException {
        ResultSet rs = MockResultSetSupport.stub(
                "id", "tenantid", "title", "salutation", "dob", "locale", "username", "password", "pwdexpirydate",
                "mobilenumber", "altcontactnumber", "emailid", "active", "name", "lastmodifiedby", "lastmodifieddate",
                "pan", "aadhaarnumber", "createdby", "createddate", "guardian", "signature", "accountlocked", "photo",
                "identificationmark", "uuid", "alternatemobilenumber", "type", "bloodgroup", "gender", "guardianrelation",
                "father_name", "mother_name", "spouse_name", "caste", "is_specially_abled", "is_identity_verified",
                "identity_verified_date", "identity_verified_source", "last_resync_date", "editted_count",
                "last_login_method", "digilockerid"
        )
                .longValue("id", 1L)
                .string("tenantid", "pb")
                .string("type", UserType.CITIZEN.toString())
                .string("bloodgroup", BloodGroup.A_POSITIVE.toString())
                .integer("gender", 2)
                .string("guardianrelation", GuardianRelation.FATHER.toString())
                .bool("active", true)
                .bool("accountlocked", false)
                .string("username", "u")
                .string("father_name", "dad")
                .integer("editted_count", 1)
                .string("digilockerid", "DL")
                .build();

        User user = new UserRowMapper().mapRow(rs, 0);

        assertThat(user.getType()).isEqualTo(UserType.CITIZEN);
        assertThat(user.getGender()).isEqualTo(Gender.MALE);
        assertThat(user.getFatherName()).isEqualTo("dad");
        assertThat(user.getDigilockerid()).isEqualTo("DL");
    }

    @Test
    void addressRowMappers_mapTypes() throws SQLException {
        ResultSet rs = MockResultSetSupport.stub("id", "type", "address", "city", "pincode", "userid", "tenantid",
                        "address2", "houseNumber", "houseName", "streetName", "landmark", "locality", "ward", "user_uuid", "version", "latitude", "longitude", "filestore_id", "status")
                .longValue("id", 3L)
                .string("type", AddressType.PERMANENT.toString())
                .string("address", "line")
                .string("city", "c")
                .string("pincode", "1")
                .longValue("userid", 9L)
                .string("tenantid", "pb")
                .string("user_uuid", "uuid")
                .longValue("version", 2L)
                .dbl("latitude", 1.1d)
                .dbl("longitude", 2.2d)
                .string("status", "ACTIVE")
                .build();

        Address v1 = new AddressRowMapper().mapRow(rs, 0);
        Address v2 = new AddressRowMapperV2().mapRow(rs, 0);

        assertThat(v1.getType()).isEqualTo(AddressType.PERMANENT);
        assertThat(v2.getUserUuid()).isEqualTo("uuid");
        assertThat(v2.getStatus()).isEqualTo("active");
    }

    @Test
    void roleRowMappers_mapRoles() throws SQLException {
        ResultSet rs = MockResultSetSupport.stub("tenantid", "code", "description", "name", "roleidtenantid")
                .string("tenantid", "pb")
                .string("code", "CITIZEN")
                .string("description", "d")
                .string("name", "Citizen")
                .string("roleidtenantid", "pb")
                .build();

        assertThat(new RoleRowMapper().mapRow(rs, 0).getCode()).isEqualTo("CITIZEN");
        assertThat(new UserRoleRowMapper().mapRow(rs, 0).getTenantId()).isEqualTo("pb");
    }

    @Test
    void userResultSetExtractor_groupsRolesAndAddresses() throws SQLException {
        ResultSet rs = MockResultSetSupport.stub(
                "id", "tenantid", "title", "salutation", "dob", "locale", "username", "password", "pwdexpirydate",
                "mobilenumber", "altcontactnumber", "emailid", "active", "name", "lastmodifiedby", "lastmodifieddate",
                "pan", "aadhaarnumber", "createdby", "createddate", "guardian", "signature", "accountlocked", "photo",
                "identificationmark", "uuid", "accountlockeddate", "alternatemobilenumber", "type", "bloodgroup", "gender",
                "guardianrelation", "role_code", "role_tenantid", "addr_id", "addr_type", "addr_address", "addr_city",
                "addr_pincode", "addr_userid", "addr_tenantid", "father_name", "digilockerid"
        )
                .longValue("id", 10L)
                .string("tenantid", "pb")
                .string("username", "usr")
                .bool("active", true)
                .bool("accountlocked", false)
                .integer("gender", 1)
                .string("role_code", "CITIZEN")
                .string("role_tenantid", "pb")
                .longValue("addr_id", 5L)
                .string("addr_type", AddressType.PERMANENT.toString())
                .string("addr_address", "addr")
                .string("addr_city", "city")
                .string("addr_pincode", "1")
                .longValue("addr_userid", 10L)
                .string("addr_tenantid", "pb")
                .string("uuid", "uuid-10")
                .build();

        when(rs.next()).thenReturn(true, false);

        UserResultSetExtractor extractor = new UserResultSetExtractor(new ObjectMapper());
        var users = extractor.extractData(rs);

        assertThat(users).hasSize(1);
        assertThat(users.get(0).getRoles()).hasSize(1);
        assertThat(users.get(0).getAddresses()).hasSize(1);
    }

    @Test
    void digilockerExtractor_mapsBasicUser() throws SQLException {
        ResultSet rs = MockResultSetSupport.stub(
                "id", "tenantid", "title", "salutation", "dob", "locale", "username", "password", "pwdexpirydate",
                "mobilenumber", "altcontactnumber", "emailid", "active", "name", "lastmodifiedby", "lastmodifieddate",
                "pan", "aadhaarnumber", "createdby", "createddate", "guardian", "signature", "accountlocked", "photo",
                "identificationmark", "uuid", "digilockerid", "accountlockeddate", "alternatemobilenumber"
        )
                .longValue("id", 1L)
                .string("digilockerid", "DL-ID")
                .string("uuid", "u")
                .bool("active", true)
                .bool("accountlocked", false)
                .build();
        when(rs.next()).thenReturn(true, false);

        var users = new DigilockerUserResultSetExtractor(new ObjectMapper()).extractData(rs);
        assertThat(users.get(0).getDigilockerid()).isEqualTo("DL-ID");
    }

    @Test
    void userResultSetExtractorV2_withoutAddressColumns() throws SQLException {
        ResultSet rs = MockResultSetSupport.stub(
                "id", "tenantid", "title", "salutation", "dob", "locale", "username", "password", "pwdexpirydate",
                "mobilenumber", "altcontactnumber", "emailid", "active", "name", "lastmodifiedby", "lastmodifieddate",
                "pan", "aadhaarnumber", "createdby", "createddate", "guardian", "signature", "accountlocked", "photo",
                "identificationmark", "uuid", "accountlockeddate", "alternatemobilenumber", "type", "bloodgroup", "gender",
                "guardianrelation", "role_code", "role_tenantid"
        )
                .longValue("id", 2L)
                .string("tenantid", "pb")
                .bool("active", true)
                .bool("accountlocked", false)
                .integer("gender", 3)
                .string("role_code", "EMPLOYEE")
                .string("role_tenantid", "pb")
                .string("uuid", "uuid-2")
                .string("username", "emp")
                .build();
        when(rs.next()).thenReturn(true, false);

        var users = new UserResultSetExtractorV2(new ObjectMapper()).extractData(rs);
        assertThat(users).hasSize(1);
        assertThat(users.get(0).getGender()).isEqualTo(Gender.OTHERS);
    }
}