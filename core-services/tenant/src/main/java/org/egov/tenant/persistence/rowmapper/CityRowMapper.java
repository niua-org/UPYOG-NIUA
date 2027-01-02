package org.egov.tenant.persistence.rowmapper;

import org.egov.tenant.persistence.entity.City;
import org.egov.tenant.persistence.entity.CitySqlNames;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.SQLException;

public class CityRowMapper implements RowMapper<City> {

    @Override
    public City mapRow(ResultSet resultSet, int i) throws SQLException {
        return City.builder()
                .id(resultSet.getLong(CitySqlNames.ID))
                .name(resultSet.getString(CitySqlNames.NAME))
                .localName(resultSet.getString(CitySqlNames.LOCAL_NAME))
                .districtCode(resultSet.getString(CitySqlNames.DISTRICT_CODE))
                .districtName(resultSet.getString(CitySqlNames.DISTRICT_NAME))
                .latitude(resultSet.getDouble(CitySqlNames.LATITUDE))
                .longitude(resultSet.getDouble(CitySqlNames.LONGITUDE))
                .tenantCode(resultSet.getString(CitySqlNames.TENANT_CODE))
                .regionName(resultSet.getString(CitySqlNames.REGION_NAME))
                .ulbGrade(resultSet.getString(CitySqlNames.ULB_GRADE))
                .createdBy(resultSet.getLong(CitySqlNames.CREATED_BY))
                .createdDate(resultSet.getTimestamp(CitySqlNames.CREATED_DATE))
                .lastModifiedBy(resultSet.getLong(CitySqlNames.LAST_MODIFIED_BY))
                .lastModifiedDate(resultSet.getTimestamp(CitySqlNames.LAST_MODIFIED_DATE))
                .shapeFileLocation(resultSet.getString(CitySqlNames.SHAPE_FILE_LOCATION))
                .captcha(resultSet.getString(CitySqlNames.CAPTCHA))
                .code(resultSet.getString(CitySqlNames.CODE))
                .build();
    }
}