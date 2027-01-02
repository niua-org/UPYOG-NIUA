package org.egov.tenant.persistence.repository;

import org.egov.tenant.domain.model.City;
import org.egov.tenant.domain.model.Tenant;
import org.egov.tenant.domain.model.TenantSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.util.Arrays.asList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.egov.tenant.persistence.entity.TenantSqlNames.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(SpringExtension.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class TenantRepositoryTest {
    private static final List<String> TENANT_CODES = asList("AP.KURNOOL");

    @MockitoBean
    private CityRepository cityRepository;

    @Autowired
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    private TenantRepository tenantRepository;

    @BeforeEach
    void setUp() {
        tenantRepository = new TenantRepository(cityRepository, namedParameterJdbcTemplate);
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql","/sql/updateTenantData.sql"})
    void test_should_retrieve_tenant() {
        TenantSearchCriteria tenantSearchCriteria = TenantSearchCriteria.builder()
            .tenantCodes(TENANT_CODES)
            .build();

        City guntoorCity = City.builder().id(1L).build();
        City kurnoolCity = City.builder().id(2L).build();

        when(cityRepository.find("AP.KURNOOL")).thenReturn(kurnoolCity);
        when(cityRepository.find("AP.GUNTOOR")).thenReturn(guntoorCity);

        List<Tenant> tenants = tenantRepository.find(tenantSearchCriteria);

        assertThat(tenants).hasSize(1);

    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql","/sql/updateTenantData.sql"})
    void test_should_return_all_tenants() {
        TenantSearchCriteria tenantSearchCriteria = TenantSearchCriteria.builder()
            .tenantCodes(null)
            .build();
        City kurnoolCity = City.builder().id(2L).build();
        City guntoorCity = City.builder().id(1L).build();
        when(cityRepository.find("AP.GUNTOOR")).thenReturn(guntoorCity);
        when(cityRepository.find("AP.KURNOOL")).thenReturn(kurnoolCity);

        List<Tenant> tenants = tenantRepository.find(tenantSearchCriteria);

        assertThat(tenants).hasSize(2);

    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql"})
    void test_should_return_count_of_tenants_with_given_tenantCode_matching() {

        Long count = tenantRepository.isTenantPresent("AP.KURNOOL");
        assertThat(count).isEqualTo(1L);
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql"})
    void test_should_return_zero_when_tenant_does_not_exist_for_the_given_tenantCode() {

        Long count = tenantRepository.isTenantPresent("NON.EXISTENT");
        assertThat(count).isZero();
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql"})
    void test_should_save_tenant() {
        City city = City.builder().id(1L).build();

        Tenant tenant = Tenant.builder()
            .code("AP.KURNOOL")
            .name("kurnool")
            .description("description")
            .domainUrl("http://egov.ap.gov.in/kurnool")
            .logoId("d45d7118-2013-11e7-93ae-92361f002671")
            .imageId("8716872c-cd50-4fbb-a0d6-722e6bc9c143")
            .type("CITY")
            .twitterUrl("twitterUrl")
            .facebookUrl("faceBookUrl")
            .emailId("email")
            .address("address")
            .contactNumber("contactNumber")
            .helpLineNumber("helpLineNumber")
            .city(city)
            .build();

        tenantRepository.save(tenant);

        List<Map<String, Object>> result = namedParameterJdbcTemplate.query("SELECT * FROM tenant", new TenantResultExtractor());
        Map<String, Object> row = result.get(0);
        assertThat(row)
            .containsEntry(ID, 1L)
            .containsEntry(CODE, "AP.KURNOOL")
            .containsEntry(NAME, "kurnool")
            .containsEntry(DESCRIPTION, "description")
            .containsEntry(DOMAIN_URL, "http://egov.ap.gov.in/kurnool")
            .containsEntry(LOGO_ID, "d45d7118-2013-11e7-93ae-92361f002671")
            .containsEntry(IMAGE_ID, "8716872c-cd50-4fbb-a0d6-722e6bc9c143")
            .containsEntry(TYPE, "CITY")
            .containsEntry(CREATED_BY, 1L)
            .containsEntry(LAST_MODIFIED_BY, 1L)
            .containsEntry(ADDRESS, "address")
            .containsEntry(CONTACT_NUMBER, "contactNumber")
            .containsEntry(HELPLINE_NUMBER, "helpLineNumber")
            .containsKeys(CREATED_DATE, LAST_MODIFIED_DATE, TWITTER_URL, FACEBOOK_URL, EMAIL_ID);
        assertThat(row.get(CREATED_DATE)).isNotNull();
        assertThat(row.get(LAST_MODIFIED_DATE)).isNotNull();
        assertThat(row.get(TWITTER_URL)).isNotNull();
        assertThat(row.get(FACEBOOK_URL)).isNotNull();
        assertThat(row.get(EMAIL_ID)).isNotNull();

        verify(cityRepository).save(city, "AP.KURNOOL");
    }

    class TenantResultExtractor implements ResultSetExtractor<List<Map<String, Object>>> {
        @Override
        public List<Map<String, Object>> extractData(ResultSet resultSet) throws SQLException, DataAccessException {
            List<Map<String, Object>> rows = new ArrayList<>();
            while (resultSet.next()) {
                Map<String, Object> row = new HashMap<String, Object>() {{
                    put(ID, resultSet.getLong(ID));
                    put(CODE, resultSet.getString(CODE));
                    put(NAME, resultSet.getString(NAME));
                    put(DESCRIPTION, resultSet.getString(DESCRIPTION));
                    put(DOMAIN_URL, resultSet.getString(DOMAIN_URL));
                    put(LOGO_ID, resultSet.getString(LOGO_ID));
                    put(IMAGE_ID, resultSet.getString(IMAGE_ID));
                    put(TYPE, resultSet.getString(TYPE));
                    put(CREATED_BY, resultSet.getLong(CREATED_BY));
                    put(CREATED_DATE, resultSet.getString(CREATED_DATE));
                    put(LAST_MODIFIED_BY, resultSet.getLong(LAST_MODIFIED_BY));
                    put(LAST_MODIFIED_DATE, resultSet.getString(LAST_MODIFIED_DATE));
                    put(TWITTER_URL, resultSet.getString(TWITTER_URL));
                    put(FACEBOOK_URL, resultSet.getString(FACEBOOK_URL));
                    put(EMAIL_ID ,resultSet.getString(EMAIL_ID));
                    put(ADDRESS,resultSet.getString(ADDRESS));
                    put(CONTACT_NUMBER,resultSet.getString(CONTACT_NUMBER));
                    put(HELPLINE_NUMBER,resultSet.getString(HELPLINE_NUMBER));
                }};

                rows.add(row);
            }
            return rows;
        }
    }


    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql","/sql/insertTenantData.sql"})
    void test_should_update_tenant() {
        City city = City.builder().id(1L).build();

        Tenant expected = Tenant.builder()
            .code("AP.KURNOOL")
            .name("kurnool")
            .description("descrdsfghjkliption")
            .domainUrl("http://egov.ap.gov.in/kurnool")
            .logoId("d45d7118-2013-11e7-93ae-92361f002671")
            .imageId("8716872c-cd50-4fbb-a0d6-722e6bc9c143")
            .type("CITY")
            .twitterUrl("twitterUrl")
            .facebookUrl("faceBookUrl")
            .emailId("email")
            .address("address")
            .contactNumber("contactNumber")
            .helpLineNumber("helpLineNumber")
            .city(city)
            .build();

        Tenant actual=  tenantRepository.update(expected);
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);

    }

}