package org.egov.tracer.http;

import feign.Logger;
import feign.Request;
import feign.Response;
import org.egov.tracer.config.TracerProperties;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class TracerFeignLoggerTest {

  @Test
  void logAndRebufferResponseWithAndWithoutBody() throws IOException {
    TracerProperties props = new TracerProperties();
    TracerFeignLogger logger = new TracerFeignLogger(props);

    Request request =
        Request.create(
            Request.HttpMethod.GET,
            "http://localhost",
            Collections.emptyMap(),
            null,
            StandardCharsets.UTF_8,
            null);
    Response noBody =
        Response.builder()
            .status(200)
            .request(request)
            .headers(Collections.emptyMap())
            .build();
    assertSame(noBody, logger.logAndRebufferResponse("key", Logger.Level.FULL, noBody, 1L));

    props.setRestTemplateDetailedLoggingEnabled(true);
    Response withBody =
        Response.builder()
            .status(200)
            .request(request)
            .headers(Collections.emptyMap())
            .body("hello", StandardCharsets.UTF_8)
            .build();
    Response rebuffed = logger.logAndRebufferResponse("key", Logger.Level.FULL, withBody, 1L);
    assertNotNull(rebuffed.body());

    IOException returned =
        logger.logIOException("cfg", Logger.Level.FULL, new IOException("io"), 0L);
    assertEquals("io", returned.getMessage());

    org.springframework.boot.logging.LoggingSystem.get(ClassLoader.getSystemClassLoader())
        .setLogLevel(TracerFeignLogger.class.getName(), org.springframework.boot.logging.LogLevel.DEBUG);
    logger.log("ExampleClient#example()", "fmt %s", "arg");
    logger.logRequest("cfg", Logger.Level.FULL, request);
    org.springframework.boot.logging.LoggingSystem.get(ClassLoader.getSystemClassLoader())
        .setLogLevel(TracerFeignLogger.class.getName(), org.springframework.boot.logging.LogLevel.INFO);
  }
}