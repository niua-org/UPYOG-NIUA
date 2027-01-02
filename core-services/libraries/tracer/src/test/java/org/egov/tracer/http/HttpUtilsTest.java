package org.egov.tracer.http;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

class HttpUtilsTest {

    @Test
    void isInterServiceCallWhenHeaderMissingOrNotTrue() {
        HttpHeaders headers = new HttpHeaders();
        assertTrue(HttpUtils.isInterServiceCall(headers));

        headers.set("x-pass-through-gateway", "false");
        assertTrue(HttpUtils.isInterServiceCall(headers));

        headers.set("x-pass-through-gateway", "TRUE");
        assertFalse(HttpUtils.isInterServiceCall(headers));
    }

    @Test
    void privateConstructor() throws Exception {
        Constructor<HttpUtils> ctor = HttpUtils.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        assertNotNull(ctor.newInstance());
    }
}