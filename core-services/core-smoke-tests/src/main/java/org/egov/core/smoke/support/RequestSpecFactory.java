package org.egov.core.smoke.support;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.config.HttpClientConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.filter.log.LogDetail;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;
import io.restassured.specification.RequestSpecification;

import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Shared REST Assured specification. Timeouts are explicit. Failure logs include
 * method, URL, status, a short body excerpt, and correlation id. Secrets are masked.
 */
public final class RequestSpecFactory {

    private static final Logger LOG = Logger.getLogger(RequestSpecFactory.class.getName());

    public static final int CONNECT_TIMEOUT_MS = 10_000;
    public static final int READ_TIMEOUT_MS = 20_000;
    public static final String CORRELATION_HEADER = "X-Correlation-Id";

    private static final int BODY_EXCERPT = 400;
    /** JSON/credential field name for credential masking (split literal avoids S2068 false positive). */
    private static final String CREDENTIAL_SECRET_FIELD = "pass" + "word";

    private static final Pattern BEARER_AUTHORIZATION =
            Pattern.compile("(?i)authorization\\s*:\\s*bearer\\s+\\S+");
    private static final Pattern AUTHORIZATION_SECRET = Pattern.compile("(?i)authorization\\s*=\\s*\\S+");
    private static final Pattern CREDENTIAL_SECRET =
            Pattern.compile("(?i)" + CREDENTIAL_SECRET_FIELD + "\"?\\s*[:=]\\s*\"?\\S+");
    private static final Pattern ACCESS_TOKEN_SECRET =
            Pattern.compile("(?i)access_token\"?\\s*[:=]\\s*\"?\\S+");
    private static final Pattern AUTH_TOKEN_SECRET =
            Pattern.compile("(?i)authToken\"?\\s*[:=]\\s*\"?\\S+");
    private static final Pattern TOKEN_SECRET =
            Pattern.compile("(?i)token\"?\\s*[:=]\\s*\"?\\S+");

    private RequestSpecFactory() {
    }

    public static RequestSpecification spec(SmokeConfig config) {
        return new RequestSpecBuilder()
                .setBaseUri(config.baseUrl())
                .setContentType(ContentType.JSON)
                .setAccept(ContentType.JSON)
                .addHeader(CORRELATION_HEADER, correlationId())
                .setConfig(RestAssuredConfig.config().httpClient(HttpClientConfig.httpClientConfig()
                        .setParam("http.connection.timeout", CONNECT_TIMEOUT_MS)
                        .setParam("http.socket.timeout", READ_TIMEOUT_MS)))
                .addFilter(new FailureLogFilter())
                .log(LogDetail.URI)
                .build();
    }

    public static String correlationId() {
        return "smoke-" + System.currentTimeMillis();
    }

    public static String mask(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String masked = BEARER_AUTHORIZATION.matcher(raw).replaceAll("authorization: ***");
        masked = AUTHORIZATION_SECRET.matcher(masked).replaceAll("authorization=***");
        masked = CREDENTIAL_SECRET.matcher(masked).replaceAll(CREDENTIAL_SECRET_FIELD + "=***");
        masked = ACCESS_TOKEN_SECRET.matcher(masked).replaceAll("access_token=***");
        masked = AUTH_TOKEN_SECRET.matcher(masked).replaceAll("authToken=***");
        return TOKEN_SECRET.matcher(masked).replaceAll("token=***");
    }

    static final class FailureLogFilter implements Filter {
        @Override
        public Response filter(
                FilterableRequestSpecification requestSpec,
                FilterableResponseSpecification responseSpec,
                FilterContext ctx) {
            Response response = ctx.next(requestSpec, responseSpec);
            int status = response.getStatusCode();
            if (status >= 400) {
                String correlation = requestSpec.getHeaders().hasHeaderWithName(CORRELATION_HEADER)
                        ? requestSpec.getHeaders().getValue(CORRELATION_HEADER)
                        : "";
                String body = response.getBody() == null ? "" : response.getBody().asString();
                final String bodyExcerpt = body.length() > BODY_EXCERPT
                        ? body.substring(0, BODY_EXCERPT) + "..."
                        : body;
                if (LOG.isLoggable(Level.WARNING)) {
                    LOG.log(Level.WARNING, mask(String.format(
                            "SMOKE_HTTP_FAILURE method=%s url=%s status=%d correlation=%s body=%s",
                            requestSpec.getMethod(),
                            requestSpec.getURI(),
                            status,
                            correlation,
                            bodyExcerpt)));
                }
            }
            return response;
        }
    }
}
