package org.egov.tenant.persistence.repository;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.egov.tenant.domain.model.City;
import org.egov.tenant.domain.model.TenantSearchCriteria;
import org.egov.tenant.persistence.entity.Tenant;
import org.egov.tenant.persistence.entity.TenantSqlNames;
import org.egov.tenant.persistence.rowmapper.TenantRowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

/**
 * Persists tenant rows and city details. Uses {@link Date} for DB timestamps; see {@code SONAR_EXCEPTIONS.md}.
 */
@SuppressWarnings("java:S2143")
@Repository
public class TenantRepository {
    private static final String TENANT_BASE_QUERY = "SELECT distinct id, code, name, description, domainurl, logoid, imageid, type, createdby, createddate, lastmodifiedby, lastmodifieddate,twitterurl,facebookurl,emailid,address,contactnumber,helplinenumber from tenant ";

    private static final String INSERT_QUERY = "INSERT INTO tenant (id, code, name, description, domainurl, logoid, imageid, type, createdby, createddate, lastmodifiedby, lastmodifieddate,twitterurl,facebookurl,emailid,address,contactnumber,helplinenumber) "
        + "VALUES (nextval('seq_tenant'), :code, :name, :description, :domainurl, :logoid, :imageid, :type, :createdby, :createddate, :lastmodifiedby, :lastmodifieddate, :twitterurl, :facebookurl,:emailid,:address,:contactnumber,:helplinenumber)";

    private static final String UPDATE_QUERY = "update tenant set name = :name, description = :description ,  domainurl = :domainurl, logoid = :logoid, imageid = :imageid, type = :type, lastmodifiedby = :lastmodifiedby, lastmodifieddate = :lastmodifieddate,twitterurl = :twitterurl,facebookurl = :facebookurl ,emailid = :emailid,address = :address ,contactnumber = :contactnumber,helplinenumber=:helplinenumber "
            + " where code = :code";

    private static final String COUNT_WITH_TENANT_CODE_QUERY = "SELECT COUNT(id) as count FROM tenant WHERE code = :code";

    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;
    private final CityRepository cityRepository;

    public TenantRepository(CityRepository cityRepository, NamedParameterJdbcTemplate namedParameterJdbcTemplate) {
        this.cityRepository = cityRepository;
        this.namedParameterJdbcTemplate = namedParameterJdbcTemplate;
    }

    public List<org.egov.tenant.domain.model.Tenant> find(TenantSearchCriteria tenantSearchCriteria) {
        List<Tenant> tenants;
        if (CollectionUtils.isEmpty(tenantSearchCriteria.getTenantCodes())) {
            tenants = getAllTenants();
        } else {
            tenants = getTenantsForGivenCodes(tenantSearchCriteria);
        }

        return tenants.stream()
            .map(Tenant::toDomain)
            .map(this::getCityForTenant)
            .toList();
    }

    private List<Tenant> getAllTenants() {
        return namedParameterJdbcTemplate.query(TENANT_BASE_QUERY, new TenantRowMapper());
    }

    private List<Tenant> getTenantsForGivenCodes(TenantSearchCriteria tenantSearchCriteria) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(TenantSqlNames.CODE, tenantSearchCriteria.getTenantCodes());
        return namedParameterJdbcTemplate.query(TENANT_BASE_QUERY + " WHERE code in (:code) ORDER BY ID", parametersMap,
                new TenantRowMapper());
    }

    private org.egov.tenant.domain.model.Tenant getCityForTenant(org.egov.tenant.domain.model.Tenant tenant) {
        City city = cityRepository.find(tenant.getCode());
        tenant.setCity(city);
        return tenant;
    }

    @Transactional
    public org.egov.tenant.domain.model.Tenant save(final org.egov.tenant.domain.model.Tenant tenant) {
        namedParameterJdbcTemplate.update(INSERT_QUERY, insertParams(tenant));
        cityRepository.save(tenant.getCity(), tenant.getCode());
        return tenant;
    }

    @Transactional
    public org.egov.tenant.domain.model.Tenant update(final org.egov.tenant.domain.model.Tenant tenant) {
        namedParameterJdbcTemplate.update(UPDATE_QUERY, updateParams(tenant));
        cityRepository.update(tenant.getCity(), tenant.getCode());
        return tenant;
    }

    public Long isTenantPresent(String tenantCode) {
        Map<String, Object> parameterMap = new HashMap<>();
        parameterMap.put(TenantSqlNames.CODE, tenantCode);

        SqlRowSet sqlRowSet = namedParameterJdbcTemplate.queryForRowSet(COUNT_WITH_TENANT_CODE_QUERY, parameterMap);
        sqlRowSet.next();
        return sqlRowSet.getLong("count");
    }

    private static Map<String, Object> insertParams(org.egov.tenant.domain.model.Tenant tenant) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(TenantSqlNames.CODE, tenant.getCode());
        parametersMap.put(TenantSqlNames.NAME, tenant.getName());
        parametersMap.put(TenantSqlNames.DESCRIPTION, tenant.getDescription());
        parametersMap.put(TenantSqlNames.DOMAIN_URL, tenant.getDomainUrl());
        parametersMap.put(TenantSqlNames.LOGO_ID, tenant.getLogoId());
        parametersMap.put(TenantSqlNames.IMAGE_ID, tenant.getImageId());
        parametersMap.put(TenantSqlNames.TYPE, tenant.getType().toString());
        parametersMap.put(TenantSqlNames.CREATED_BY, 1L);
        parametersMap.put(TenantSqlNames.CREATED_DATE, new Date());
        parametersMap.put(TenantSqlNames.LAST_MODIFIED_BY, 1L);
        parametersMap.put(TenantSqlNames.LAST_MODIFIED_DATE, new Date());
        parametersMap.put(TenantSqlNames.TWITTER_URL, tenant.getTwitterUrl());
        parametersMap.put(TenantSqlNames.FACEBOOK_URL, tenant.getFacebookUrl());
        parametersMap.put(TenantSqlNames.ADDRESS, tenant.getAddress());
        parametersMap.put(TenantSqlNames.CONTACT_NUMBER, tenant.getContactNumber());
        parametersMap.put(TenantSqlNames.HELPLINE_NUMBER, tenant.getHelpLineNumber());
        parametersMap.put(TenantSqlNames.EMAIL_ID, tenant.getEmailId());
        return parametersMap;
    }

    private static Map<String, Object> updateParams(org.egov.tenant.domain.model.Tenant tenant) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(TenantSqlNames.NAME, tenant.getName());
        parametersMap.put(TenantSqlNames.DESCRIPTION, tenant.getDescription());
        parametersMap.put(TenantSqlNames.DOMAIN_URL, tenant.getDomainUrl());
        parametersMap.put(TenantSqlNames.LOGO_ID, tenant.getLogoId());
        parametersMap.put(TenantSqlNames.IMAGE_ID, tenant.getImageId());
        parametersMap.put(TenantSqlNames.TYPE, tenant.getType().toString());
        parametersMap.put(TenantSqlNames.LAST_MODIFIED_BY, 1L);
        parametersMap.put(TenantSqlNames.LAST_MODIFIED_DATE, new Date());
        parametersMap.put(TenantSqlNames.TWITTER_URL, tenant.getTwitterUrl());
        parametersMap.put(TenantSqlNames.FACEBOOK_URL, tenant.getFacebookUrl());
        parametersMap.put(TenantSqlNames.EMAIL_ID, tenant.getEmailId());
        parametersMap.put(TenantSqlNames.ADDRESS, tenant.getAddress());
        parametersMap.put(TenantSqlNames.CONTACT_NUMBER, tenant.getContactNumber());
        parametersMap.put(TenantSqlNames.HELPLINE_NUMBER, tenant.getHelpLineNumber());
        parametersMap.put(TenantSqlNames.CODE, tenant.getCode());
        return parametersMap;
    }
}