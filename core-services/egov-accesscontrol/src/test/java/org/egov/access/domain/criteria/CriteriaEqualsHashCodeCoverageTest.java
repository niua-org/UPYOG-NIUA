package org.egov.access.domain.criteria;

import org.junit.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.egov.access.testsupport.EqualsBranchCoverageHelper.coverEquals;
import static org.egov.access.testsupport.EqualsBranchCoverageHelper.coverHashCodeNullField;

import java.lang.reflect.Field;

public class CriteriaEqualsHashCodeCoverageTest {

    @Test
    public void validateActionCriteriaEqualsAndHashCodeBranches() {
        ValidateActionCriteria full = criteria("pb", "/u", List.of("R"));
        assertThat(full).isEqualTo(criteria("pb", "/u", List.of("R")));
        assertThat(full.equals(null)).isFalse();
        assertThat(full.equals("x")).isFalse();
        assertThat(full.hashCode()).isEqualTo(criteria("pb", "/u", List.of("R")).hashCode());

        ValidateActionCriteria nullTenantVac = criteria(null, "/u", List.of("R"));
        assertThat(nullTenantVac).isEqualTo(criteria(null, "/u", List.of("R")));
        assertThat(full).isNotEqualTo(nullTenantVac);
        assertThat(nullTenantVac).isNotEqualTo(full);
        assertThat(full.hashCode()).isNotEqualTo(nullTenantVac.hashCode());

        ValidateActionCriteria nullUrl = criteria("pb", null, List.of("R"));
        assertThat(nullUrl).isEqualTo(criteria("pb", null, List.of("R")));
        assertThat(full).isNotEqualTo(nullUrl);
        assertThat(nullUrl).isNotEqualTo(full);

        ValidateActionCriteria nullRoles = criteria("pb", "/u", null);
        assertThat(nullRoles).isEqualTo(criteria("pb", "/u", null));
        assertThat(full).isNotEqualTo(nullRoles);
        assertThat(nullRoles).isNotEqualTo(full);

        assertThat(full).isNotEqualTo(criteria("x", "/u", List.of("R")));
        assertThat(full).isNotEqualTo(criteria("pb", "/x", List.of("R")));
        assertThat(full).isNotEqualTo(criteria("pb", "/u", List.of("X")));

        assertThat(criteria(null, null, null)).isEqualTo(criteria(null, null, null));
        assertThat(criteria(null, null, null).hashCode()).isEqualTo(criteria(null, null, null).hashCode());
        assertThat(full.hashCode()).isNotEqualTo(criteria(null, null, null).hashCode());
    }

    @Test
    public void actionSearchCriteriaEqualsAndHashCodeBranches() {
        ActionSearchCriteria full = ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R"))
                .featureIds(List.of(1L)).build();
        assertThat(full.equals(full)).isTrue();
        assertThat(full).isEqualTo(ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R"))
                .featureIds(List.of(1L)).build());

        assertThat(ActionSearchCriteria.builder().tenantId(null).roleCodes(List.of("R")).featureIds(List.of(1L)).build())
                .isEqualTo(ActionSearchCriteria.builder().tenantId(null).roleCodes(List.of("R")).featureIds(List.of(1L))
                        .build());
        ActionSearchCriteria nullTenant = ActionSearchCriteria.builder().tenantId(null).roleCodes(List.of("R"))
                .featureIds(List.of(1L)).build();
        assertThat(full).isNotEqualTo(nullTenant);
        assertThat(nullTenant).isNotEqualTo(full);

        assertThat(ActionSearchCriteria.builder().tenantId("pb").roleCodes(null).featureIds(List.of(1L)).build())
                .isEqualTo(ActionSearchCriteria.builder().tenantId("pb").roleCodes(null).featureIds(List.of(1L))
                        .build());
        ActionSearchCriteria nullRoleCodes = ActionSearchCriteria.builder().tenantId("pb").roleCodes(null)
                .featureIds(List.of(1L)).build();
        assertThat(full).isNotEqualTo(nullRoleCodes);
        assertThat(nullRoleCodes).isNotEqualTo(full);

        assertThat(ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R")).featureIds(null).build())
                .isEqualTo(ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R")).featureIds(null)
                        .build());
        ActionSearchCriteria nullFeatureIds = ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R"))
                .featureIds(null).build();
        assertThat(full).isNotEqualTo(nullFeatureIds);
        assertThat(nullFeatureIds).isNotEqualTo(full);

        assertThat(full.hashCode()).isNotEqualTo(
                ActionSearchCriteria.builder().tenantId(null).roleCodes(List.of("R")).featureIds(List.of(1L)).build()
                        .hashCode());
        ActionSearchCriteria allNull = ActionSearchCriteria.builder().tenantId(null).roleCodes(null).featureIds(null)
                .build();
        assertThat(allNull.hashCode()).isEqualTo(
                ActionSearchCriteria.builder().tenantId(null).roleCodes(null).featureIds(null).build().hashCode());

        assertThat(full).isNotEqualTo(new CannotEqualActionSearchCriteria());

        coverHashCodeNullField(
                () -> ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R")).featureIds(List.of(1L))
                        .build(),
                c -> ReflectionTestUtils.setField(c, "tenantId", null));
        coverNullFieldEqualsBranches(ActionSearchCriteria.class, "tenantId",
                () -> ActionSearchCriteria.builder().tenantId("pb").roleCodes(List.of("R")).featureIds(List.of(1L))
                        .build());
    }

    @Test
    public void roleSearchCriteriaEqualsAndHashCodeBranches() {
        RoleSearchCriteria full = RoleSearchCriteria.builder().tenantId("pb").codes(List.of("C")).build();
        assertThat(full.equals(full)).isTrue();
        assertThat(full).isEqualTo(RoleSearchCriteria.builder().tenantId("pb").codes(List.of("C")).build());

        assertThat(RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build())
                .isEqualTo(RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build());
        RoleSearchCriteria nullTenantRsc = RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build();
        assertThat(full).isNotEqualTo(nullTenantRsc);
        assertThat(nullTenantRsc).isNotEqualTo(full);

        assertThat(RoleSearchCriteria.builder().tenantId("pb").codes(null).build())
                .isEqualTo(RoleSearchCriteria.builder().tenantId("pb").codes(null).build());
        RoleSearchCriteria nullCodes = RoleSearchCriteria.builder().tenantId("pb").codes(null).build();
        assertThat(full).isNotEqualTo(nullCodes);
        assertThat(nullCodes).isNotEqualTo(full);

        assertThat(full).isNotEqualTo(RoleSearchCriteria.builder().tenantId("x").codes(List.of("C")).build());
        assertThat(full.hashCode()).isNotEqualTo(RoleSearchCriteria.builder().tenantId(null).codes(List.of("C")).build()
                .hashCode());
        assertThat(RoleSearchCriteria.builder().tenantId(null).codes(null).build().hashCode()).isEqualTo(
                RoleSearchCriteria.builder().tenantId(null).codes(null).build().hashCode());
        assertThat(full).isNotEqualTo(new CannotEqualRoleSearchCriteria());
        assertThat(RoleSearchCriteria.builder().tenantId(null).codes(null).build())
                .isEqualTo(RoleSearchCriteria.builder().tenantId(null).codes(null).build());

        coverHashCodeNullField(() -> RoleSearchCriteria.builder().tenantId("pb").codes(List.of("C")).build(),
                c -> ReflectionTestUtils.setField(c, "codes", null));
        coverNullFieldEqualsBranches(RoleSearchCriteria.class, "tenantId",
                () -> RoleSearchCriteria.builder().tenantId("pb").codes(List.of("C")).build());
    }

    @Test
    public void validateActionCriteriaCanEqualBranch() {
        ValidateActionCriteria full = criteria("pb", "/u", List.of("R"));
        assertThat(full).isEqualTo(full);
        assertThat(full).isNotEqualTo(new CannotEqualValidateActionCriteria());
    }

    private static <T> void coverNullFieldEqualsBranches(Class<T> type, String fieldName,
            java.util.function.Supplier<T> fullInstance) {
        try {
            Field field = type.getDeclaredField(fieldName);
            coverEquals(fullInstance, instance -> ReflectionTestUtils.setField(instance, fieldName, null), field);
        } catch (NoSuchFieldException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ValidateActionCriteria criteria(String tenantId, String actionUrl, List<String> roleNames) {
        return ValidateActionCriteria.builder().tenantId(tenantId).actionUrl(actionUrl).roleNames(roleNames).build();
    }

    static final class CannotEqualActionSearchCriteria extends ActionSearchCriteria {
        CannotEqualActionSearchCriteria() {
            super(List.of("R"), List.of(1L), "pb");
        }

        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualRoleSearchCriteria extends RoleSearchCriteria {
        CannotEqualRoleSearchCriteria() {
            super(List.of("C"), "pb");
        }

        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }

    static final class CannotEqualValidateActionCriteria extends ValidateActionCriteria {
        CannotEqualValidateActionCriteria() {
            super(List.of("R"), "pb", "/u");
        }

        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }
}