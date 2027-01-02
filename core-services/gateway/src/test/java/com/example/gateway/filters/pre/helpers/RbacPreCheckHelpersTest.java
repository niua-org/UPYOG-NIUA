package com.example.gateway.filters.pre.helpers;

import com.example.gateway.config.ApplicationProperties;
import com.example.gateway.testsupport.RbacPreCheckAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.server.RequestPath;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;

import java.util.List;
import java.util.stream.Stream;

import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RbacPreCheckHelpersTest {

    enum BodyStyle {
        JSON,
        FORM_DATA
    }

    @Mock
    private ApplicationProperties applicationProperties;
    @Mock
    private ServerWebExchange exchange;
    @Mock
    private ServerHttpRequest request;
    @Mock
    private RequestPath requestPath;

    private RbacPreCheckFilterHelper jsonHelper;
    private RbacPreCheckFormDataFilterHelper formDataHelper;

    @BeforeEach
    void setUp() {
        List<String> anonymous = List.of("/public/ping");
        jsonHelper = new RbacPreCheckFilterHelper(anonymous, applicationProperties);
        formDataHelper = new RbacPreCheckFormDataFilterHelper(anonymous, applicationProperties);
        when(exchange.getRequest()).thenReturn(request);
        when(request.getPath()).thenReturn(requestPath);
    }

    static Stream<Arguments> rbacFlagCases() {
        return RbacPreCheckAssertions.standardRbacFlagCases()
                .flatMap(caseArgs -> Stream.of(BodyStyle.values()).map(style -> Arguments.of(
                        style,
                        caseArgs.get()[0],
                        caseArgs.get()[1],
                        caseArgs.get()[2])));
    }

    @ParameterizedTest(name = "{0} path={1} open={2} -> rbacFlag={3}")
    @MethodSource("rbacFlagCases")
    void apply_setsRbacFlag(BodyStyle bodyStyle, String path, List<String> openWhitelist, boolean expectedFlag) {
        if (bodyStyle == BodyStyle.JSON) {
            RbacPreCheckAssertions.assertJsonBodyRbacFlag(
                    jsonHelper, exchange, requestPath, applicationProperties, path, openWhitelist, expectedFlag);
        } else {
            RbacPreCheckAssertions.assertFormDataRbacFlag(
                    formDataHelper, exchange, requestPath, applicationProperties, path, openWhitelist, expectedFlag);
        }
    }
}