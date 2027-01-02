package org.egov.user.web.controller.resolver;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.egov.common.contract.request.RequestInfo;
import org.egov.user.web.contract.multiauth.AuthType;
import org.egov.user.web.contract.multiauth.LoginV2Request;
import org.egov.user.util.MaskUtils;
import org.springframework.stereotype.Component;

/**
 * Resolver component responsible for parsing, defaulting, and enriching incoming {@link LoginV2Request} payloads.
 *
 * <p>Adheres strictly to the Single Responsibility Principle (SRP):
 * Extracts HTTP headers, client IP addresses, and form/query fallback parameters away from the REST controller.</p>
 *
 * @author UPYOG Team
 * @since 1.0.0
 */
@Component
@Slf4j
public class LoginV2RequestResolver {

    /**
     * Resolves the effective {@link LoginV2Request} from request body and servlet request parameters.
     *
     * @param requestBody optional JSON body binding
     * @param servletRequest underlying servlet request for query/form parameter extraction
     * @return fully enriched and normalized {@link LoginV2Request}
     */
    public LoginV2Request resolve(LoginV2Request requestBody, HttpServletRequest servletRequest) {
        String clientIp = resolveClientIp(servletRequest);
        log.debug("[LOGIN-V2-RESOLVER] Resolving loginv2 request from client IP: {}", clientIp);

        LoginV2Request target = (requestBody != null) ? requestBody : new LoginV2Request();

        // 1. Fallback parameter binding from query / form-data
        if (servletRequest != null) {
            enrichFromParameters(target, servletRequest);
        }

        // 2. Default RequestInfo if absent
        if (target.getRequestInfo() == null) {
            log.debug("[LOGIN-V2-RESOLVER] RequestInfo missing in payload. Generating synthetic RequestInfo.");
            target.setRequestInfo(RequestInfo.builder()
                    .apiId("egov-user-loginv2")
                    .ver("2.0")
                    .ts(System.currentTimeMillis())
                    .action("_login")
                    .msgId("msg-" + System.currentTimeMillis())
                    .build());
        }

        log.info("[LOGIN-V2-RESOLVER] Resolved request: authType={}, tenantId={}, mobile={}, aadhaar={}, familyId={}",
                target.getAuthType(),
                target.getTenantId(),
                MaskUtils.maskMobile(target.getMobileNumber(), "N/A"),
                MaskUtils.maskAadhaar(target.getAadhaarNumber(), "N/A"),
                target.getFamilyId());

        return target;
    }

    /**
     * Extracts client IP from proxy headers (X-Forwarded-For, X-Real-IP) or remote socket address.
     *
     * @param request HTTP request
     * @return client IP address string
     */
    public String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "UNKNOWN";
        }
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (StringUtils.isNotBlank(xForwardedFor)) {
            return xForwardedFor.split(",")[0].trim();
        }
        String xRealIp = request.getHeader("X-Real-IP");
        if (StringUtils.isNotBlank(xRealIp)) {
            return xRealIp.trim();
        }
        return request.getRemoteAddr();
    }

    /**
     * Extracts query parameters and form parameters from the servlet request to populate any missing
     * attributes on the target LoginV2Request.
     *
     * @param target  the LoginV2Request to enrich
     * @param request the HttpServletRequest containing query/form parameters
     */
    private void enrichFromParameters(LoginV2Request target, HttpServletRequest request) {
        bindStringParameter(request, "tenantId", target.getTenantId(), target::setTenantId);
        bindStringParameter(request, "mobileNumber", target.getMobileNumber(), target::setMobileNumber);
        bindStringParameter(request, "otp", target.getOtp(), target::setOtp);
        bindStringParameter(request, "aadhaarNumber", target.getAadhaarNumber(), target::setAadhaarNumber);
        bindStringParameter(request, "txnId", target.getTxnId(), target::setTxnId);
        bindStringParameter(request, "referenceId", target.getReferenceId(), target::setReferenceId);
        bindStringParameter(request, "familyId", target.getFamilyId(), target::setFamilyId);
        bindStringParameter(request, "name", target.getName(), target::setName);
        bindStringParameter(request, "scope", target.getScope(), target::setScope);
        bindStringParameter(request, "userType", target.getUserType(), target::setUserType);
        bindAuthTypeParameter(target, request);
        bindSelectedUserUuidParameter(target, request);
    }

    private void bindStringParameter(HttpServletRequest request, String parameterName, String currentValue,
                                     java.util.function.Consumer<String> setter) {
        if (StringUtils.isNotBlank(currentValue) || request.getParameter(parameterName) == null) {
            return;
        }
        setter.accept(request.getParameter(parameterName).trim());
    }

    private void bindAuthTypeParameter(LoginV2Request target, HttpServletRequest request) {
        if (target.getAuthType() != null || request.getParameter("authType") == null) {
            return;
        }
        try {
            target.setAuthType(AuthType.fromValue(request.getParameter("authType")));
        } catch (Exception e) {
            log.warn("[LOGIN-V2-RESOLVER] Could not parse authType query parameter '{}': {}",
                    request.getParameter("authType"), e.getMessage());
        }
    }

    private void bindSelectedUserUuidParameter(LoginV2Request target, HttpServletRequest request) {
        if (StringUtils.isNotBlank(target.getSelectedUserUuid())) {
            return;
        }
        if (request.getParameter("selectedUserUuid") != null) {
            target.setSelectedUserUuid(request.getParameter("selectedUserUuid").trim());
        } else if (request.getParameter("userUuid") != null) {
            target.setSelectedUserUuid(request.getParameter("userUuid").trim());
        } else if (request.getParameter("uuid") != null) {
            target.setSelectedUserUuid(request.getParameter("uuid").trim());
        }
    }
}
