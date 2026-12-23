package org.egov.pg.config;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.core.env.Environment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class AppPropertiesTest {

    @Mock
    private Environment environment;

    @Test
    public void constructorLoadsAllRequiredPropertiesTest() {
        when(environment.getRequiredProperty(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            if ("pg.earlyReconcileJobRunInterval.mins".equals(key)
                    || "pg.earlyReconcileJobRunIntervalRefund.mins".equals(key)) {
                return "5";
            }
            if (key.startsWith("pg.is.") || key.contains("notification.sms.enabled") || key.contains("localization.statelevel")) {
                return "true";
            }
            return "value-" + key;
        });

        AppProperties properties = new AppProperties(environment);
        assertEquals(Integer.valueOf(5), properties.getEarlyReconcileJobRunInterval());
        assertEquals("value-egov.idgen.host", properties.getIdGenHost());
        assertEquals(true, properties.getIsSMSEnable());
        assertNotNull(properties.toString());
    }
}