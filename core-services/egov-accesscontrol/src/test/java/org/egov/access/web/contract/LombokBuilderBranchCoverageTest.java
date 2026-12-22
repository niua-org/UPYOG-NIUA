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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
        assertThatThrownBy(() -> ActionValidationContract.builder().allowed(null)).isInstanceOf(NullPointerException.class);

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
        assertThatThrownBy(() -> TenantRoleContract.builder().tenantId(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> TenantRoleContract.builder().roles(null)).isInstanceOf(NullPointerException.class);

        TenantRoleContract tenantRole = TenantRoleContract.builder().tenantId("pb").roles(List.of()).build();
        assertThatThrownBy(() -> ValidateActionContract.builder().tenantRole(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ValidateActionContract.builder().actionUrl(null))
                .isInstanceOf(NullPointerException.class);

        ValidateActionContract validateAction = ValidateActionContract.builder().actionUrl("/u").tenantRole(tenantRole)
                .build();
        assertThatThrownBy(() -> ValidateActionRequest.builder().requestInfo(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ValidateActionRequest.builder().validateAction(null))
                .isInstanceOf(NullPointerException.class);
        assertThat(ValidateActionRequest.builder().requestInfo(new RequestInfo()).validateAction(validateAction)
                .build().getValidateAction()).isEqualTo(validateAction);

        assertThat(new ValidateActionRequest()).isNotNull();
        assertThat(new ValidateActionRequest(new RequestInfo(), validateAction).getValidateAction()).isEqualTo(
                validateAction);
        assertThat(new ValidateActionContract()).isNotNull();
        assertThat(new TenantRoleContract()).isNotNull();

        assertThatThrownBy(() -> new TenantRoleContract(null, Collections.emptyList()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new TenantRoleContract("pb", null)).isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> new ValidateActionContract(null, "/u")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ValidateActionContract(tenantRole, null)).isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> new ValidateActionRequest(null, validateAction))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ValidateActionRequest(new RequestInfo(), null))
                .isInstanceOf(NullPointerException.class);

        assertThatThrownBy(() -> new ActionValidationContract((String) null))
                .isInstanceOf(NullPointerException.class);
    }
}