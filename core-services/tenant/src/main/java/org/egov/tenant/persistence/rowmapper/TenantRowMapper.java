package org.egov.tenant.persistence.rowmapper;

import org.egov.tenant.domain.model.TenantType;
import org.egov.tenant.persistence.entity.Tenant;
import org.egov.tenant.persistence.entity.TenantSqlNames;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.SQLException;

public class TenantRowMapper implements RowMapper<Tenant> {

    @Override
    public Tenant mapRow(final ResultSet rs, final int rowNum) throws SQLException {

        return Tenant.builder()
            .id(rs.getLong(TenantSqlNames.id))
            .code(rs.getString(TenantSqlNames.code))
            .name(rs.getString(TenantSqlNames.name))
            .description(rs.getString(TenantSqlNames.description))
            .domainUrl(rs.getString(TenantSqlNames.domainUrl))
            .logoId(rs.getString(TenantSqlNames.logoId))
            .imageId(rs.getString(TenantSqlNames.imageId))
            .type(TenantType.valueOf(rs.getString(TenantSqlNames.type)))
            .twitterUrl(rs.getString(TenantSqlNames.twitterUrl))
            .facebookUrl(rs.getString(TenantSqlNames.facebookUrl))
            .emailId(rs.getString(TenantSqlNames.emailId))
            .address(rs.getString(TenantSqlNames.address))
            .contactNumber(rs.getString(TenantSqlNames.contactNumber))
            .helplineNumber(rs.getString(TenantSqlNames.helplineNumber))
            .build();
    }
}