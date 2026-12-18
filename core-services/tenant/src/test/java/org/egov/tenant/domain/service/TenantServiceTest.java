package org.egov.tenant.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.egov.tenant.domain.exception.DuplicateTenantCodeException;
import org.egov.tenant.domain.model.City;
import org.egov.tenant.domain.model.Tenant;
import org.egov.tenant.persistence.repository.MdmsRepository;
import org.egov.tenant.persistence.repository.TenantRepository;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

@RunWith(MockitoJUnitRunner.class)
public class TenantServiceTest {

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private MdmsRepository mdmsRepository;

    private TenantService tenantService;

    @Before
    public void setUp() {
        tenantService = new TenantService(tenantRepository, mdmsRepository, "default", "tenant", "tenants", "code");
    }

    @Test
    public void test_should_save_when_tenant_is_valid() {
        City city = City.builder().name("name").ulbGrade("grade").build();
        Tenant tenant = Tenant.builder()
                .code("code")
                .name("name")
                .logoId("logo")
                .imageId("image")
                .type("CITY")
                .city(city)
                .build();
        when(tenantRepository.isTenantPresent("code")).thenReturn(0L);
        when(tenantRepository.save(tenant)).thenReturn(tenant);

        Tenant result = tenantService.createTenant(tenant);

        assertThat(result).isEqualTo(tenant);
    }

    @Test
    public void test_should_throw_exception_when_tenant_code_already_present() {
        City city = City.builder().name("name").ulbGrade("grade").build();
        Tenant tenant = Tenant.builder()
                .code("code")
                .name("name")
                .logoId("logo")
                .imageId("image")
                .type("CITY")
                .city(city)
                .build();
        when(tenantRepository.isTenantPresent("code")).thenReturn(1L);

        assertThatThrownBy(() -> tenantService.createTenant(tenant))
                .isInstanceOf(DuplicateTenantCodeException.class);

        verify(tenantRepository, never()).save(tenant);
    }
}