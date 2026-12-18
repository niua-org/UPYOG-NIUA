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

@Repository
public class TenantRepository {
    private static final String tenantBaseQuery = "SELECT distinct id, code, name, description, domainurl, logoid, imageid, type, createdby, createddate, lastmodifiedby, lastmodifieddate,twitterurl,facebookurl,emailid,address,contactnumber,helplinenumber from tenant ";

    private static final String insertQuery = "INSERT INTO tenant (id, code, name, description, domainurl, logoid, imageid, type, createdby, createddate, lastmodifiedby, lastmodifieddate,twitterurl,facebookurl,emailid,address,contactnumber,helplinenumber) "
        + "VALUES (nextval('seq_tenant'), :code, :name, :description, :domainurl, :logoid, :imageid, :type, :createdby, :createddate, :lastmodifiedby, :lastmodifieddate, :twitterurl, :facebookurl,:emailid,:address,:contactnumber,:helplinenumber)";

    private static final String updateQuery = "update tenant set name = :name, description = :description ,  domainurl = :domainurl, logoid = :logoid, imageid = :imageid, type = :type, lastmodifiedby = :lastmodifiedby, lastmodifieddate = :lastmodifieddate,twitterurl = :twitterurl,facebookurl = :facebookurl ,emailid = :emailid,address = :address ,contactnumber = :contactnumber,helplinenumber=:helplinenumber "
            + " where code = :code";

    private static final String countWithTenantCodeQuery = "SELECT COUNT(id) as count FROM tenant WHERE code = :code";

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
        return namedParameterJdbcTemplate.query(tenantBaseQuery, new TenantRowMapper());
    }

    private List<Tenant> getTenantsForGivenCodes(TenantSearchCriteria tenantSearchCriteria) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(TenantSqlNames.code, tenantSearchCriteria.getTenantCodes());
        return namedParameterJdbcTemplate.query(tenantBaseQuery + " WHERE code in (:code) ORDER BY ID", parametersMap,
                new TenantRowMapper());
    }

    private org.egov.tenant.domain.model.Tenant getCityForTenant(org.egov.tenant.domain.model.Tenant tenant) {
        City city = cityRepository.find(tenant.getCode());
        tenant.setCity(city);
        return tenant;
    }

    @Transactional
    public org.egov.tenant.domain.model.Tenant save(final org.egov.tenant.domain.model.Tenant tenant) {
        namedParameterJdbcTemplate.update(insertQuery, insertParams(tenant));
        cityRepository.save(tenant.getCity(), tenant.getCode());
        return tenant;
    }

    @Transactional
    public org.egov.tenant.domain.model.Tenant update(final org.egov.tenant.domain.model.Tenant tenant) {
        namedParameterJdbcTemplate.update(updateQuery, updateParams(tenant));
        cityRepository.update(tenant.getCity(), tenant.getCode());
        return tenant;
    }

    public Long isTenantPresent(String tenantCode) {
        Map<String, Object> parameterMap = new HashMap<>();
        parameterMap.put(TenantSqlNames.code, tenantCode);

        SqlRowSet sqlRowSet = namedParameterJdbcTemplate.queryForRowSet(countWithTenantCodeQuery, parameterMap);
        sqlRowSet.next();
        return sqlRowSet.getLong("count");
    }

    private static Map<String, Object> insertParams(org.egov.tenant.domain.model.Tenant tenant) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(TenantSqlNames.code, tenant.getCode());
        parametersMap.put(TenantSqlNames.name, tenant.getName());
        parametersMap.put(TenantSqlNames.description, tenant.getDescription());
        parametersMap.put(TenantSqlNames.domainUrl, tenant.getDomainUrl());
        parametersMap.put(TenantSqlNames.logoId, tenant.getLogoId());
        parametersMap.put(TenantSqlNames.imageId, tenant.getImageId());
        parametersMap.put(TenantSqlNames.type, tenant.getType().toString());
        parametersMap.put(TenantSqlNames.createdBy, 1L);
        parametersMap.put(TenantSqlNames.createdDate, new Date());
        parametersMap.put(TenantSqlNames.lastModifiedBy, 1L);
        parametersMap.put(TenantSqlNames.lastModifiedDate, new Date());
        parametersMap.put(TenantSqlNames.twitterUrl, tenant.getTwitterUrl());
        parametersMap.put(TenantSqlNames.facebookUrl, tenant.getFacebookUrl());
        parametersMap.put(TenantSqlNames.address, tenant.getAddress());
        parametersMap.put(TenantSqlNames.contactNumber, tenant.getContactNumber());
        parametersMap.put(TenantSqlNames.helplineNumber, tenant.getHelpLineNumber());
        parametersMap.put(TenantSqlNames.emailId, tenant.getEmailId());
        return parametersMap;
    }

    private static Map<String, Object> updateParams(org.egov.tenant.domain.model.Tenant tenant) {
        Map<String, Object> parametersMap = new HashMap<>();
        parametersMap.put(TenantSqlNames.name, tenant.getName());
        parametersMap.put(TenantSqlNames.description, tenant.getDescription());
        parametersMap.put(TenantSqlNames.domainUrl, tenant.getDomainUrl());
        parametersMap.put(TenantSqlNames.logoId, tenant.getLogoId());
        parametersMap.put(TenantSqlNames.imageId, tenant.getImageId());
        parametersMap.put(TenantSqlNames.type, tenant.getType().toString());
        parametersMap.put(TenantSqlNames.lastModifiedBy, 1L);
        parametersMap.put(TenantSqlNames.lastModifiedDate, new Date());
        parametersMap.put(TenantSqlNames.twitterUrl, tenant.getTwitterUrl());
        parametersMap.put(TenantSqlNames.facebookUrl, tenant.getFacebookUrl());
        parametersMap.put(TenantSqlNames.emailId, tenant.getEmailId());
        parametersMap.put(TenantSqlNames.address, tenant.getAddress());
        parametersMap.put(TenantSqlNames.contactNumber, tenant.getContactNumber());
        parametersMap.put(TenantSqlNames.helplineNumber, tenant.getHelpLineNumber());
        parametersMap.put(TenantSqlNames.code, tenant.getCode());
        return parametersMap;
    }
}