package org.egov.core.smoke;

import io.restassured.response.Response;

/** Interprets actuator-style health responses used by core-service smokes. */
public final class HealthCheck {

    private HealthCheck() {
    }

    public static boolean healthy(Response response) {
        if (response.statusCode() != 200) {
            return false;
        }
        String body = response.getBody() == null ? "" : response.asString();
        return body.isBlank() || body.contains("UP");
    }
}