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
            .id(rs.getLong(TenantSqlNames.ID))
            .code(rs.getString(TenantSqlNames.CODE))
            .name(rs.getString(TenantSqlNames.NAME))
            .description(rs.getString(TenantSqlNames.DESCRIPTION))
            .domainUrl(rs.getString(TenantSqlNames.DOMAIN_URL))
            .logoId(rs.getString(TenantSqlNames.LOGO_ID))
            .imageId(rs.getString(TenantSqlNames.IMAGE_ID))
            .type(TenantType.valueOf(rs.getString(TenantSqlNames.TYPE)))
            .twitterUrl(rs.getString(TenantSqlNames.TWITTER_URL))
            .facebookUrl(rs.getString(TenantSqlNames.FACEBOOK_URL))
            .emailId(rs.getString(TenantSqlNames.EMAIL_ID))
            .address(rs.getString(TenantSqlNames.ADDRESS))
            .contactNumber(rs.getString(TenantSqlNames.CONTACT_NUMBER))
            .helplineNumber(rs.getString(TenantSqlNames.HELPLINE_NUMBER))
            .build();
    }
}