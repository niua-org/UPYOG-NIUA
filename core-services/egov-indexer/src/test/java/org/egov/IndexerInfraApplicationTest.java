package org.egov;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;
import org.springframework.cache.CacheManager;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestTemplate;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

class IndexerInfraApplicationTest {

    @Test
    void restTemplateBeanFactory_returnsClient() {
        IndexerInfraApplication application = new IndexerInfraApplication(mock(Environment.class));

        assertThat(application.restTemplate()).isNotNull();
    }

    @Test
    void cacheManager_createsMasterDataCache() throws Exception {
        IndexerInfraApplication application = new IndexerInfraApplication(mock(Environment.class));
        Field expiry = IndexerInfraApplication.class.getDeclaredField("mdmsMasterExpiry");
        expiry.setAccessible(true);
        expiry.setInt(application, 15);

        CacheManager cacheManager = application.cacheManager();

        assertThat(cacheManager.getCacheNames()).contains("masterData");
    }

    @Test
    void main_delegatesToSpringBoot() {
        try (MockedStatic<SpringApplication> springBoot = mockStatic(SpringApplication.class)) {
            ConfigurableApplicationContext ctx = mock(ConfigurableApplicationContext.class);
            springBoot.when(() -> SpringApplication.run(IndexerInfraApplication.class, new String[] {}))
                    .thenReturn(ctx);

            IndexerInfraApplication.main(new String[] {});

            springBoot.verify(() -> SpringApplication.run(IndexerInfraApplication.class, new String[] {}));
        }
    }
}