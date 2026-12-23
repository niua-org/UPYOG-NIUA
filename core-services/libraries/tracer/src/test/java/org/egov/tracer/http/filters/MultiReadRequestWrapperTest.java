package org.egov.tracer.http.filters;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MultiReadRequestWrapperTest {

    @Test
    void readBodyTwiceFromCache() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("{\"a\":1}".getBytes());
        MultiReadRequestWrapper wrapper = new MultiReadRequestWrapper(request);

        String first = new String(wrapper.getInputStream().readAllBytes());
        String second = new String(wrapper.getInputStream().readAllBytes());
        assertEquals(first, second);

        BufferedReader reader = wrapper.getReader();
        assertNotNull(reader.readLine());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("x".getBytes());
        wrapper.update(out);
        assertEquals(1, wrapper.getInputStream().readAllBytes().length);
    }

    @Test
    void cachedInputStreamLifecycle() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("x".getBytes());
        MultiReadRequestWrapper wrapper = new MultiReadRequestWrapper(request);
        MultiReadRequestWrapper.CachedServletInputStream stream =
                (MultiReadRequestWrapper.CachedServletInputStream) wrapper.getInputStream();

        assertTrue(stream.isReady());
        assertTrue(stream.isFinished());
        while (stream.read() != -1) {
            // drain stream
        }

        ReadListener listener = mock(ReadListener.class);
        stream.setReadListener(listener);
        verifyNoInteractions(listener);
    }

    @Test
    void isFinishedFalseWhenNoBytesAvailable() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(new byte[0]);
        MultiReadRequestWrapper wrapper = new MultiReadRequestWrapper(request);
        MultiReadRequestWrapper.CachedServletInputStream stream =
                (MultiReadRequestWrapper.CachedServletInputStream) wrapper.getInputStream();
        assertFalse(stream.isFinished());
    }
}