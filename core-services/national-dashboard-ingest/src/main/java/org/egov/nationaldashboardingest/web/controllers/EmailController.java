package org.egov.nationaldashboardingest.web.controllers;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.egov.common.contract.request.RequestInfo;
import org.egov.nationaldashboardingest.service.StateFetchService;
import org.egov.nationaldashboardingest.utils.EmailUtil;
import org.egov.nationaldashboardingest.web.models.RequestInfoWrapper;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/email")
@RequiredArgsConstructor
public class EmailController {

    private final StateFetchService stateFetch;
    private final EmailUtil emailUtil;

    @PostMapping("/_sendEmail")
    public void sendEmailtoMissingState(@RequestBody RequestInfoWrapper requestInfoWrapper,
            HttpServletResponse response) throws IOException {
        RequestInfo requestInfo = requestInfoWrapper.getRequestInfo();
        log.info("Received RequestInfo: {}", requestInfo);
        Map<String, Map<String, Object>> responseList = stateFetch.stateList(requestInfo);
        emailUtil.sendEmail(requestInfo, responseList);
    }
}