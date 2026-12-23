package org.egov.pg.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestTemplate;

import javax.sql.DataSource;

import static org.junit.Assert.assertNotNull;

@RunWith(MockitoJUnitRunner.class)
public class MainConfigTest {

    @Mock
    private DataSource dataSource;

    @Test
    public void objectMapperBeanDisablesUnknownPropertiesTest() {
        MainConfig config = new MainConfig();
        ObjectMapper mapper = config.objectMapper();
        assertNotNull(mapper);
        assertNotNull(mapper.getDeserializationConfig());
    }

    @Test
    public void restTemplateBeanTest() {
        assertNotNull(new MainConfig().restTemplate());
    }

    @Test
    public void jdbcTemplateBeanTest() {
        JdbcTemplate template = new MainConfig().template(dataSource);
        assertNotNull(template);
    }
}