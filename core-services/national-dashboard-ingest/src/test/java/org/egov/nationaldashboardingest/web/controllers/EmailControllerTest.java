package org.egov.nationaldashboardingest.web.controllers;

import jakarta.servlet.http.HttpServletResponse;
import org.egov.nationaldashboardingest.service.StateFetchService;
import org.egov.nationaldashboardingest.support.NationalDashboardTestFixtures;
import org.egov.nationaldashboardingest.utils.EmailUtil;
import org.egov.nationaldashboardingest.web.models.RequestInfoWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailControllerTest {

    @Mock
    private StateFetchService stateFetchService;
    @Mock
    private EmailUtil emailUtil;
    @Mock
    private HttpServletResponse response;

    @InjectMocks
    private EmailController emailController;

    @Test
    void sendsEmail() throws Exception {
        RequestInfoWrapper wrapper = new RequestInfoWrapper(NationalDashboardTestFixtures.requestInfo("u", "t"));
        when(stateFetchService.stateList(wrapper.getRequestInfo())).thenReturn(Map.of());
        emailController.sendEmailtoMissingState(wrapper, response);
        verify(emailUtil).sendEmail(wrapper.getRequestInfo(), Map.of());
    }
}