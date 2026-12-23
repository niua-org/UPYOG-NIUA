package org.egov.tenant.persistence.repository;

import org.egov.tenant.domain.model.City;
import org.egov.tenant.persistence.entity.CitySqlNames;
import org.egov.tenant.persistence.rowmapper.CityRowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

@Repository
public class CityRepository {

    private static final String insertQuery = "INSERT INTO city(id, name, localname, districtcode, districtname, regionname, longitude, latitude, tenantcode, ulbgrade, createdby, createddate, lastmodifiedby, lastmodifieddate,shapefilelocation,captcha,code) "
        + "VALUES (nextval('seq_city'), :name, :localname, :districtcode, :districtname, :regionname, :longitude, :latitude, :tenantcode, :ulbgrade, :createdby, :createddate, :lastmodifiedby, :lastmodifieddate,:shapefilelocation, :captcha, :code)";

    private static final String updateQuery = "update city set  name =:name, localname = :localname, districtcode = :districtcode, districtname = :districtname, regionname = :regionname, longitude = :longitude, latitude =:latitude, ulbgrade = :ulbgrade, "
            + " lastmodifiedby =:lastmodifiedby, lastmodifieddate =:lastmodifieddate, shapefilelocation=:shapefilelocation, captcha = :captcha, code = :code"
            + " where tenantcode = :tenantcode ";

    private static final String selectQuery = "SELECT * FROM city WHERE tenantcode = :tenantcode";

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public CityRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    public City save(City city, String tenantCode) {
        namedParameterJdbcTemplate.update(insertQuery, cityMutationParams(city, tenantCode));
        return city;
    }

    public City update(City city, String tenantCode) {
        namedParameterJdbcTemplate.update(updateQuery, cityMutationParams(city, tenantCode));
        return city;
    }

    public City find(String tenantCode) {
        Map<String, Object> parameterMap = new HashMap<>();
        parameterMap.put(CitySqlNames.tenantCode, tenantCode);
        return namedParameterJdbcTemplate.query(selectQuery, parameterMap, new CityRowMapper()).get(0).toDomain();
    }

    private static Map<String, Object> cityMutationParams(City city, String tenantCode) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(CitySqlNames.name, city.getName());
        parametersMap.put(CitySqlNames.localName, city.getLocalName());
        parametersMap.put(CitySqlNames.districtCode, city.getDistrictCode());
        parametersMap.put(CitySqlNames.districtName, city.getDistrictName());
        parametersMap.put(CitySqlNames.regionName, city.getRegionName());
        parametersMap.put(CitySqlNames.longitude, city.getLongitude());
        parametersMap.put(CitySqlNames.latitude, city.getLatitude());
        parametersMap.put(CitySqlNames.ulbGrade, city.getUlbGrade());
        parametersMap.put(CitySqlNames.tenantCode, tenantCode);
        parametersMap.put(CitySqlNames.createdBy, city.getCreatedBy());
        parametersMap.put(CitySqlNames.createdDate, city.getCreatedDate());
        parametersMap.put(CitySqlNames.lastModifiedBy, city.getLastModifiedBy());
        parametersMap.put(CitySqlNames.lastModifiedDate, city.getLastModifiedDate());
        parametersMap.put(CitySqlNames.shapeFileLocation, city.getShapeFileLocation());
        parametersMap.put(CitySqlNames.captcha, city.getCaptcha());
        parametersMap.put(CitySqlNames.code, city.getCode());
        return parametersMap;
    }
}