package org.egov.access.web.contract;

import org.egov.access.web.contract.role.RoleContract;
import org.egov.access.web.contract.validateaction.ActionValidationContract;
import org.egov.access.web.contract.validateaction.TenantRoleContract;
import org.egov.access.web.contract.validateaction.ValidateActionContract;
import org.egov.access.web.contract.validateaction.ValidateActionRequest;
import org.egov.access.web.contract.validateaction.ValidateActionResponse;
import org.egov.common.contract.request.RequestInfo;
import org.egov.common.contract.response.ResponseInfo;
import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertThrows;

public class LombokBuilderBranchCoverageTest {

    @Test
    public void tenantRoleAndValidateActionBuildersCoverBranches() {
        TenantRoleContract full = TenantRoleContract.builder().tenantId("pb")
                .roles(List.of(RoleContract.builder().name("n").code("c").build())).build();
        assertThat(full.getTenantId()).isEqualTo("pb");
        assertThat(TenantRoleContract.builder().roles(Collections.emptyList()).tenantId("pb").build().getRoles())
                .isEmpty();
        assertThat(TenantRoleContract.builder().tenantId("pb").roles(Collections.emptyList()).build().getTenantId())
                .isEqualTo("pb");

        ValidateActionContract validateAction = ValidateActionContract.builder().actionUrl("/u").tenantRole(full)
                .build();
        assertThat(ValidateActionContract.builder().tenantRole(full).actionUrl("/u").build().getActionUrl())
                .isEqualTo("/u");
        assertThat(
                ValidateActionContract.builder().actionUrl("/v").tenantRole(full).build().getActionUrl()).isEqualTo("/v");

        ValidateActionRequest request = ValidateActionRequest.builder().requestInfo(new RequestInfo())
                .validateAction(validateAction).build();
        assertThat(request.getValidateAction()).isEqualTo(validateAction);
    }

    @Test
    public void actionValidationAndResponseContracts() {
        ActionValidationContract validation = ActionValidationContract.builder().allowed("true").build();
        assertThat(validation.getAllowed()).isEqualTo("true");
        assertThat(ActionValidationContract.builder().allowed("true").allowed("false").build().getAllowed())
                .isEqualTo("false");
        assertThat(new ActionValidationContract()).isNotNull();
        assertThat(new ActionValidationContract("true").getAllowed()).isEqualTo("true");
        ActionValidationContract.ActionValidationContractBuilder avBuilder = ActionValidationContract.builder();
        assertThrows(NullPointerException.class, () -> avBuilder.allowed(null));

        ValidateActionResponse response = new ValidateActionResponse(
                ResponseInfo.builder().status("200").build(), validation);
        assertThat(response.getResponseInfo().getStatus()).isEqualTo("200");
        assertThat(response.getActionValidation()).isSameAs(validation);
        assertThat(new ValidateActionResponse()).isNotNull();
        assertThat(ValidateActionResponse.builder().responseInfo(ResponseInfo.builder().build())
                .actionValidation(validation).build().getActionValidation()).isEqualTo(validation);
    }

    @Test
    public void nonNullBuilderMethodsRejectNullArguments() {
        TenantRoleContract.TenantRoleContractBuilder trBuilder = TenantRoleContract.builder();
        assertThrows(NullPointerException.class, () -> trBuilder.tenantId(null));
        assertThrows(NullPointerException.class, () -> trBuilder.roles(null));

        TenantRoleContract tenantRole = TenantRoleContract.builder().tenantId("pb").roles(List.of()).build();
        ValidateActionContract.ValidateActionContractBuilder vaBuilder = ValidateActionContract.builder();
        assertThrows(NullPointerException.class, () -> vaBuilder.tenantRole(null));
        assertThrows(NullPointerException.class, () -> vaBuilder.actionUrl(null));

        ValidateActionContract validateAction = ValidateActionContract.builder().actionUrl("/u").tenantRole(tenantRole)
                .build();
        ValidateActionRequest.ValidateActionRequestBuilder varBuilder = ValidateActionRequest.builder();
        assertThrows(NullPointerException.class, () -> varBuilder.requestInfo(null));
        assertThrows(NullPointerException.class, () -> varBuilder.validateAction(null));
        assertThat(ValidateActionRequest.builder().requestInfo(new RequestInfo()).validateAction(validateAction)
                .build().getValidateAction()).isEqualTo(validateAction);

        assertThat(new ValidateActionRequest()).isNotNull();
        assertThat(new ValidateActionRequest(new RequestInfo(), validateAction).getValidateAction()).isEqualTo(
                validateAction);
        assertThat(new ValidateActionContract()).isNotNull();
        assertThat(new TenantRoleContract()).isNotNull();

        assertThrows(NullPointerException.class, () -> new TenantRoleContract(null, Collections.emptyList()));
        assertThrows(NullPointerException.class, () -> new TenantRoleContract("pb", null));

        assertThrows(NullPointerException.class, () -> new ValidateActionContract(null, "/u"));
        assertThrows(NullPointerException.class, () -> new ValidateActionContract(tenantRole, null));

        assertThrows(NullPointerException.class, () -> new ValidateActionRequest(null, validateAction));
        RequestInfo reqInfo = new RequestInfo();
        assertThrows(NullPointerException.class, () -> new ValidateActionRequest(reqInfo, null));

        assertThrows(NullPointerException.class, () -> new ActionValidationContract((String) null));
    }
}