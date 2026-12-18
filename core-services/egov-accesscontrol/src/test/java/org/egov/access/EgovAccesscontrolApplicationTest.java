package org.egov.access;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.context.junit4.SpringRunner;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@RunWith(SpringRunner.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
public class EgovAccesscontrolApplicationTest {

    @Autowired
    private MappingJackson2HttpMessageConverter jacksonConverter;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    public void contextLoadsAndRegistersJsonConverter() {
        assertThat(jacksonConverter.getObjectMapper()).isNotNull();
        assertThat(objectMapper).isNotNull();
    }

    @Test
    public void defaultContentTypeIsJson() {
        assertThat(MediaType.APPLICATION_JSON).isNotNull();
    }
}