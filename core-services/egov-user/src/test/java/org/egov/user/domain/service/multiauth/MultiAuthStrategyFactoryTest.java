package org.egov.user.domain.service.multiauth;

import org.egov.tracer.model.CustomException;
import org.egov.user.domain.service.multiauth.strategy.MultiAuthStrategy;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MultiAuthStrategyFactoryTest {

    @Mock
    private MultiAuthStrategy mobileStrategy;

    private MultiAuthStrategyFactory factory;

    @BeforeEach
    void setUp() {
        lenient().when(mobileStrategy.supports(any())).thenReturn(false);
        lenient().when(mobileStrategy.supports(AuthType.MOBILE_NUMBER)).thenReturn(true);
        lenient().when(mobileStrategy.canHandle(any())).thenReturn(false);
        factory = new MultiAuthStrategyFactory(List.of(mobileStrategy));
    }

    @Test
    void getStrategy_nullRequest_throwsCustomException() {
        assertThatThrownBy(() -> factory.getStrategy((LoginV2Request) null))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void getStrategy_byAuthType_returnsRegisteredStrategy() {
        MultiAuthStrategy strategy = factory.getStrategy(AuthType.MOBILE_NUMBER);

        assertThat(strategy).isSameAs(mobileStrategy);
    }

    @Test
    void getStrategy_unknownAuthType_throwsCustomException() {
        assertThatThrownBy(() -> factory.getStrategy(AuthType.FAMILY_ID))
                .isInstanceOf(CustomException.class);
    }

    @Test
    void getStrategy_dynamicResolution_usesCanHandle() {
        when(mobileStrategy.canHandle(org.mockito.ArgumentMatchers.any())).thenReturn(true);
        LoginV2Request request = LoginV2Request.builder().tenantId("pb").otp("123456").build();

        assertThat(factory.getStrategy(request)).isSameAs(mobileStrategy);
    }

    @Test
    void getStrategy_noHandler_throwsCustomException() {
        factory = new MultiAuthStrategyFactory(Collections.emptyList());
        LoginV2Request request = LoginV2Request.builder().tenantId("pb").otp("123456").build();

        assertThatThrownBy(() -> factory.getStrategy(request))
                .isInstanceOf(CustomException.class);
    }
}