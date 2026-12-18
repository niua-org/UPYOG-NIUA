package org.egov.tenant.persistence.rowmapper;

import org.egov.tenant.persistence.entity.City;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.egov.tenant.persistence.entity.CitySqlNames.*;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class CityRowMapperTest {

    @Mock
    ResultSet resultSet;

    @Test
    public void test_should_map_result_set_to_entity() throws java.sql.SQLException {
        Instant fixedInstant = Instant.parse("1990-07-23T00:00:00Z");
        Date date = Date.from(fixedInstant);
        Timestamp timestamp = new Timestamp(date.getTime());

        when(resultSet.getLong(id)).thenReturn(1L);
        when(resultSet.getString(name)).thenReturn("Bengaluru");
        when(resultSet.getString(localName)).thenReturn("local name");
        when(resultSet.getString(districtCode)).thenReturn("district code");
        when(resultSet.getString(districtName)).thenReturn("district name");
        when(resultSet.getString(regionName)).thenReturn("region name");
        when(resultSet.getDouble(longitude)).thenReturn(35.234);
        when(resultSet.getDouble(latitude)).thenReturn(75.234);
        when(resultSet.getString(tenantCode)).thenReturn("AP.GUNTOOR");
        when(resultSet.getTimestamp(createdDate)).thenReturn(timestamp);
        when(resultSet.getLong(createdBy)).thenReturn(1L);
        when(resultSet.getTimestamp(lastModifiedDate)).thenReturn(timestamp);
        when(resultSet.getLong(lastModifiedBy)).thenReturn(1L);
        when(resultSet.getString(shapeFileLocation)).thenReturn("shapeFileLocation");
        when(resultSet.getString(captcha)).thenReturn("captcha");

        CityRowMapper cityRowMapper = new CityRowMapper();

        City city = cityRowMapper.mapRow(resultSet, 1);

        assertThat(city.getId()).isEqualTo(1);
        assertThat(city.getName()).isEqualTo("Bengaluru");
        assertThat(city.getLocalName()).isEqualTo("local name");
        assertThat(city.getDistrictCode()).isEqualTo("district code");
        assertThat(city.getDistrictName()).isEqualTo("district name");
        assertThat(city.getRegionName()).isEqualTo("region name");
        assertThat(city.getLongitude()).isEqualTo(35.234);
        assertThat(city.getLatitude()).isEqualTo(75.234);
        assertThat(city.getTenantCode()).isEqualTo("AP.GUNTOOR");
        assertThat(city.getCreatedDate().toInstant()).isCloseTo(fixedInstant, within(1, SECONDS));
        assertThat(city.getCreatedBy()).isEqualTo(1L);
        assertThat(city.getLastModifiedDate().toInstant()).isCloseTo(fixedInstant, within(1, SECONDS));
        assertThat(city.getLastModifiedBy()).isEqualTo(1L);
        assertThat(city.getShapeFileLocation()).isEqualTo("shapeFileLocation");
        assertThat(city.getCaptcha()).isEqualTo("captcha");
    }
}