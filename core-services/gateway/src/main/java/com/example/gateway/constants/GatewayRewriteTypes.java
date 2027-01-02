package com.example.gateway.constants;

import org.springframework.core.ParameterizedTypeReference;

import java.util.Map;

public final class GatewayRewriteTypes {

    public static final ParameterizedTypeReference<Map<String, Object>> MAP_STRING_OBJECT =
            new ParameterizedTypeReference<>() {};

    public static final ParameterizedTypeReference<String> STRING =
            new ParameterizedTypeReference<>() {};

    private GatewayRewriteTypes() {
    }
}