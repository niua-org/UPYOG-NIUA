package org.egov.tenant.persistence.repository;

import org.egov.tenant.domain.model.City;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.junit4.SpringRunner;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.egov.tenant.persistence.entity.CitySqlNames.*;

@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public class CityRepositoryTest {

    private CityRepository cityRepository;

    @Autowired
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @Before
    public void setUp() {
        cityRepository = new CityRepository(namedParameterJdbcTemplate);
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql"})
    public void test_should_create_city() {
        City city = City.builder()
            .name("Bengaluru")
            .localName("local name")
            .districtCode("AB")
            .districtName("district")
            .regionName("region name")
            .ulbGrade("municipality")
            .longitude(35.345)
            .latitude(75.234)
            .shapeFileLocation("shapeFileLocation")
            .captcha("captcha")
            .code("code")
            .build();

        cityRepository.save(city, "AP.KURNOOL");

        List<Map<String, Object>> result = namedParameterJdbcTemplate.query("SELECT * FROM city", new CityResultExtractor());

        Map<String, Object> row = result.get(0);
        assertThat(row).containsEntry(id, 1L);
        assertThat(row).containsEntry(name, "Bengaluru");
        assertThat(row).containsEntry(localName, "local name");
        assertThat(row).containsEntry(districtCode, "AB");
        assertThat(row).containsEntry(districtName, "district");
        assertThat(row).containsEntry(regionName, "region name");
        assertThat(row).containsEntry(ulbGrade, "municipality");
        assertThat(row).containsEntry(shapeFileLocation, "shapeFileLocation");
        assertThat(row).containsEntry(captcha, "captcha");
        assertThat(row).containsEntry(code, "code");
    }

    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql", "/sql/insertCityData.sql", "/sql/updateCityData.sql"})
    public void test_should_retrieve_city() {
        City city = cityRepository.find("AP.KURNOOL");
        long expectedMillis = java.time.Instant.parse("1990-07-23T00:00:00Z").toEpochMilli();

        assertThat(city.getId()).isEqualTo(1L);
        assertThat(city.getName()).isEqualTo("Bengaluru");
        assertThat(city.getLocalName()).isEqualTo("localname");
        assertThat(city.getDistrictCode()).isEqualTo("ABC");
        assertThat(city.getDistrictName()).isEqualTo("Udupi");
        assertThat(city.getRegionName()).isEqualTo("Region");
        assertThat(city.getLongitude()).isEqualTo(34.567);
        assertThat(city.getLatitude()).isEqualTo(74.566);
        assertThat(city.getTenantCode()).isEqualTo("AP.KURNOOL");
        assertThat(city.getUlbGrade()).isEqualTo("Municipality");
        assertThat(city.getCreatedBy()).isEqualTo(1L);
        assertThat(city.getCreatedDate().getTime()).isEqualTo(expectedMillis);
        assertThat(city.getLastModifiedBy()).isEqualTo(1L);
        assertThat(city.getShapeFileLocation()).isEqualTo("shapeFileLocation");
        assertThat(city.getCaptcha()).isEqualTo("captcha");
        assertThat(city.getCode()).isEqualTo("1016");
    }

    class CityResultExtractor implements ResultSetExtractor<List<Map<String, Object>>> {
        @Override
        public List<Map<String, Object>> extractData(ResultSet resultSet) throws SQLException, DataAccessException {
            List<Map<String, Object>> rows = new ArrayList<>();
            while (resultSet.next()) {
                Map<String, Object> row = new HashMap<String, Object>() {{
                    put(id, resultSet.getLong(id));
                    put(name, resultSet.getString(name));
                    put(localName, resultSet.getString(localName));
                    put(districtCode, resultSet.getString(districtCode));
                    put(districtName, resultSet.getString(districtName));
                    put(regionName, resultSet.getString(regionName));
                    put(longitude, resultSet.getDouble(longitude));
                    put(latitude, resultSet.getDouble(latitude));
                    put(tenantCode, resultSet.getString(tenantCode));
                    put(ulbGrade, resultSet.getString(ulbGrade));
                    put(createdBy, resultSet.getLong(createdBy));
                    put(createdDate, resultSet.getString(createdDate));
                    put(lastModifiedBy, resultSet.getLong(lastModifiedBy));
                    put(lastModifiedDate, resultSet.getString(lastModifiedDate));
                    put(shapeFileLocation, resultSet.getString(shapeFileLocation));
                    put(captcha,resultSet.getString(captcha));    
                    put(code,resultSet.getString(code));
                    
                }};

                rows.add(row);
            }
            return rows;
        }
    }
    
    
    @Test
    @Sql(scripts = {"/sql/clearCity.sql", "/sql/clearTenant.sql", "/sql/insertTenantData.sql","/sql/insertCityData.sql"})
    public void test_should_update_city() {
        City city = City.builder()
            .name("Hyderabad")
            .localName("local name1")
            .districtCode("AB")
            .districtName("district")
            .regionName("region name")
            .ulbGrade("municipality")
            .longitude(35.345)
            .latitude(75.234)
            .shapeFileLocation("shapeFileLocation")
            .captcha("captcha")
            .code("code")
            .build();

        cityRepository.update(city, "AP.KURNOOL");

        List<Map<String, Object>> result = namedParameterJdbcTemplate.query("SELECT * FROM city", new CityResultExtractor());

        Map<String, Object> row = result.get(0);
        assertThat(row).containsEntry(id, 1L);
        assertThat(row).containsEntry(name, "Hyderabad");
        assertThat(row).containsEntry(localName, "local name1");
        assertThat(row).containsEntry(districtCode, "AB");
        assertThat(row).containsEntry(districtName, "district");
        assertThat(row).containsEntry(regionName, "region name");
        assertThat(row).containsEntry(ulbGrade, "municipality");
        assertThat(row.get(shapeFileLocation)).isNotNull();
        assertThat(row.get(captcha)).isNotNull();
        assertThat(row.get(code)).isNotNull();
        
    }

}