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

    private static final String INSERT_QUERY = "INSERT INTO city(id, name, localname, districtcode, districtname, regionname, longitude, latitude, tenantcode, ulbgrade, createdby, createddate, lastmodifiedby, lastmodifieddate,shapefilelocation,captcha,code) "
        + "VALUES (nextval('seq_city'), :name, :localname, :districtcode, :districtname, :regionname, :longitude, :latitude, :tenantcode, :ulbgrade, :createdby, :createddate, :lastmodifiedby, :lastmodifieddate,:shapefilelocation, :captcha, :code)";

    private static final String UPDATE_QUERY = "update city set  name =:name, localname = :localname, districtcode = :districtcode, districtname = :districtname, regionname = :regionname, longitude = :longitude, latitude =:latitude, ulbgrade = :ulbgrade, "
            + " lastmodifiedby =:lastmodifiedby, lastmodifieddate =:lastmodifieddate, shapefilelocation=:shapefilelocation, captcha = :captcha, code = :code"
            + " where tenantcode = :tenantcode ";

    private static final String SELECT_QUERY = "SELECT * FROM city WHERE tenantcode = :tenantcode";

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public CityRepository(NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    public City save(City city, String tenantCode) {
        namedParameterJdbcTemplate.update(INSERT_QUERY, cityMutationParams(city, tenantCode));
        return city;
    }

    public City update(City city, String tenantCode) {
        namedParameterJdbcTemplate.update(UPDATE_QUERY, cityMutationParams(city, tenantCode));
        return city;
    }

    public City find(String tenantCode) {
        Map<String, Object> parameterMap = new HashMap<>();
        parameterMap.put(CitySqlNames.TENANT_CODE, tenantCode);
        return namedParameterJdbcTemplate.query(SELECT_QUERY, parameterMap, new CityRowMapper()).get(0).toDomain();
    }

    private static Map<String, Object> cityMutationParams(City city, String tenantCode) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(CitySqlNames.NAME, city.getName());
        parametersMap.put(CitySqlNames.LOCAL_NAME, city.getLocalName());
        parametersMap.put(CitySqlNames.DISTRICT_CODE, city.getDistrictCode());
        parametersMap.put(CitySqlNames.DISTRICT_NAME, city.getDistrictName());
        parametersMap.put(CitySqlNames.REGION_NAME, city.getRegionName());
        parametersMap.put(CitySqlNames.LONGITUDE, city.getLongitude());
        parametersMap.put(CitySqlNames.LATITUDE, city.getLatitude());
        parametersMap.put(CitySqlNames.ULB_GRADE, city.getUlbGrade());
        parametersMap.put(CitySqlNames.TENANT_CODE, tenantCode);
        parametersMap.put(CitySqlNames.CREATED_BY, city.getCreatedBy());
        parametersMap.put(CitySqlNames.CREATED_DATE, city.getCreatedDate());
        parametersMap.put(CitySqlNames.LAST_MODIFIED_BY, city.getLastModifiedBy());
        parametersMap.put(CitySqlNames.LAST_MODIFIED_DATE, city.getLastModifiedDate());
        parametersMap.put(CitySqlNames.SHAPE_FILE_LOCATION, city.getShapeFileLocation());
        parametersMap.put(CitySqlNames.CAPTCHA, city.getCaptcha());
        parametersMap.put(CitySqlNames.CODE, city.getCode());
        return parametersMap;
    }
}