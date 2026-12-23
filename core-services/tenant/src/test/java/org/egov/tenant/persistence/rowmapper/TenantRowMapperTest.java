package org.egov.tenant.persistence.rowmapper;

import org.egov.tenant.domain.model.TenantType;
import org.egov.tenant.persistence.entity.Tenant;
import org.egov.tenant.persistence.entity.TenantSqlNames;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import java.sql.ResultSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class TenantRowMapperTest {

    @Mock
    ResultSet resultSet;

    @Test
    public void test_should_map_result_set_to_model() throws java.sql.SQLException {
        when(resultSet.getLong(TenantSqlNames.id)).thenReturn(1L);
        when(resultSet.getString(TenantSqlNames.code)).thenReturn("AP.KURNOOL");
        when(resultSet.getString(TenantSqlNames.name)).thenReturn("kurnool");
        when(resultSet.getString(TenantSqlNames.description)).thenReturn("description");
        when(resultSet.getString(TenantSqlNames.domainUrl)).thenReturn("domainurl");
        when(resultSet.getString(TenantSqlNames.logoId)).thenReturn("logoid");
        when(resultSet.getString(TenantSqlNames.imageId)).thenReturn("imageid");
        when(resultSet.getString(TenantSqlNames.type)).thenReturn("CITY");
        when(resultSet.getString(TenantSqlNames.twitterUrl)).thenReturn("twitterUrl");
        when(resultSet.getString(TenantSqlNames.facebookUrl)).thenReturn("faceBookUrl");
        when(resultSet.getString(TenantSqlNames.emailId)).thenReturn("email");
        when(resultSet.getString(TenantSqlNames.address)).thenReturn("address");
        when(resultSet.getString(TenantSqlNames.contactNumber)).thenReturn("contactNumber");
        when(resultSet.getString(TenantSqlNames.helplineNumber)).thenReturn("helpLineNumber");

        TenantRowMapper tenantRowMapper = new TenantRowMapper();

        Tenant tenant = tenantRowMapper.mapRow(resultSet, 1);

        assertThat(tenant.getId()).isEqualTo(1L);
        assertThat(tenant.getCode()).isEqualTo("AP.KURNOOL");
        assertThat(tenant.getName()).isEqualTo("kurnool");
        assertThat(tenant.getDescription()).isEqualTo("description");
        assertThat(tenant.getDomainUrl()).isEqualTo("domainurl");
        assertThat(tenant.getLogoId()).isEqualTo("logoid");
        assertThat(tenant.getImageId()).isEqualTo("imageid");
        assertThat(tenant.getType()).isEqualTo(TenantType.CITY);
        assertThat(tenant.getTwitterUrl()).isEqualTo("twitterUrl");
        assertThat(tenant.getFacebookUrl()).isEqualTo("faceBookUrl");
        assertThat(tenant.getEmailId()).isEqualTo("email");
        assertThat(tenant.getAddress()).isEqualTo("address");
        assertThat(tenant.getContactNumber()).isEqualTo("contactNumber");
        assertThat(tenant.getHelplineNumber()).isEqualTo("helpLineNumber");
    }
}