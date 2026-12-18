package org.egov.tenant.persistence.repository;

import org.egov.tenant.domain.model.City;
import org.egov.tenant.domain.model.Tenant;
import org.egov.tenant.domain.model.TenantSearchCriteria;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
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

    @MockBean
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
    public void test_should_retrieve_tenant() {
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
    public void test_should_return_all_tenants() {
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
    public void test_should_return_count_of_tenants_with_given_tenantCode_matching() {

        Long count = tenantRepository.isTenantPresent("AP.KURNOOL");
        assertThat(count).isEqualTo(1L);
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql"})
    public void test_should_return_zero_when_tenant_does_not_exist_for_the_given_tenantCode() {

        Long count = tenantRepository.isTenantPresent("NON.EXISTENT");
        assertThat(count).isZero();
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql"})
    public void test_should_save_tenant() {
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
        assertThat(row).containsEntry(id, 1L);
        assertThat(row).containsEntry(code, "AP.KURNOOL");
        assertThat(row).containsEntry(name, "kurnool");
        assertThat(row).containsEntry(description, "description");
        assertThat(row).containsEntry(domainUrl, "http://egov.ap.gov.in/kurnool");
        assertThat(row).containsEntry(logoId, "d45d7118-2013-11e7-93ae-92361f002671");
        assertThat(row).containsEntry(imageId, "8716872c-cd50-4fbb-a0d6-722e6bc9c143");
        assertThat(row).containsEntry(type, "CITY");
        assertThat(row).containsEntry(createdBy, 1L);
        assertThat(row.get(createdDate)).isNotNull();
        assertThat(row).containsEntry(lastModifiedBy, 1L);
        assertThat(row.get(lastModifiedDate)).isNotNull();
        assertThat(row.get(twitterUrl)).isNotNull();
        assertThat(row.get(facebookUrl)).isNotNull();
        assertThat(row.get(emailId)).isNotNull();
        assertThat(row).containsEntry(address, "address");
        assertThat(row).containsEntry(contactNumber, "contactNumber");
        assertThat(row).containsEntry(helplineNumber, "helpLineNumber");

        verify(cityRepository).save(city, "AP.KURNOOL");
    }

    class TenantResultExtractor implements ResultSetExtractor<List<Map<String, Object>>> {
        @Override
        public List<Map<String, Object>> extractData(ResultSet resultSet) throws SQLException, DataAccessException {
            List<Map<String, Object>> rows = new ArrayList<>();
            while (resultSet.next()) {
                Map<String, Object> row = new HashMap<String, Object>() {{
                    put(id, resultSet.getLong(id));
                    put(code, resultSet.getString(code));
                    put(name, resultSet.getString(name));
                    put(description, resultSet.getString(description));
                    put(domainUrl, resultSet.getString(domainUrl));
                    put(logoId, resultSet.getString(logoId));
                    put(imageId, resultSet.getString(imageId));
                    put(type, resultSet.getString(type));
                    put(createdBy, resultSet.getLong(createdBy));
                    put(createdDate, resultSet.getString(createdDate));
                    put(lastModifiedBy, resultSet.getLong(lastModifiedBy));
                    put(lastModifiedDate, resultSet.getString(lastModifiedDate));
                    put(twitterUrl, resultSet.getString(twitterUrl));
                    put(facebookUrl, resultSet.getString(facebookUrl));
                    put(emailId ,resultSet.getString(emailId));
                    put(address,resultSet.getString(address));
                    put(contactNumber,resultSet.getString(contactNumber));
                    put(helplineNumber,resultSet.getString(helplineNumber)); 
                }};

                rows.add(row);
            }
            return rows;
        }
    }
    
    
    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql","/sql/insertTenantData.sql"})
    public void test_should_update_tenant() {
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