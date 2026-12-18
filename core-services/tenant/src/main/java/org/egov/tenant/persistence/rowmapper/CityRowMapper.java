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
                .id(resultSet.getLong(CitySqlNames.id))
                .name(resultSet.getString(CitySqlNames.name))
                .localName(resultSet.getString(CitySqlNames.localName))
                .districtCode(resultSet.getString(CitySqlNames.districtCode))
                .districtName(resultSet.getString(CitySqlNames.districtName))
                .latitude(resultSet.getDouble(CitySqlNames.latitude))
                .longitude(resultSet.getDouble(CitySqlNames.longitude))
                .tenantCode(resultSet.getString(CitySqlNames.tenantCode))
                .regionName(resultSet.getString(CitySqlNames.regionName))
                .ulbGrade(resultSet.getString(CitySqlNames.ulbGrade))
                .createdBy(resultSet.getLong(CitySqlNames.createdBy))
                .createdDate(resultSet.getTimestamp(CitySqlNames.createdDate))
                .lastModifiedBy(resultSet.getLong(CitySqlNames.lastModifiedBy))
                .lastModifiedDate(resultSet.getTimestamp(CitySqlNames.lastModifiedDate))
                .shapeFileLocation(resultSet.getString(CitySqlNames.shapeFileLocation))
                .captcha(resultSet.getString(CitySqlNames.captcha))
                .code(resultSet.getString(CitySqlNames.code))
                .build();
    }
}