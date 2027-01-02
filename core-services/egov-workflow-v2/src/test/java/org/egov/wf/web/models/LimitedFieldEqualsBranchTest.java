package org.egov.wf.web.models;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class LimitedFieldEqualsBranchTest {

    static Stream<Arguments> cases() {
        return Stream.of(
                Arguments.of(Action.builder().tenantId("pb").currentState("A").action("X").nextState("B")
                        .roles(List.of("R")).build(), "tenantId", "other"),
                Arguments.of(State.builder().tenantId("pb").businessServiceId("bs").state("OPEN").build(), "state",
                        "CLOSED"),
                Arguments.of(BusinessService.builder().tenantId("pb").businessService("TL").build(), "businessService",
                        "PT"),
                Arguments.of(ProcessInstance.builder().id("pi-1").tenantId("pb").build(), "id", "pi-2"),
                Arguments.of(Document.builder().id("doc-1").tenantId("pb").build(), "id", "doc-2"));
    }

    @ParameterizedTest(name = "{index}")
    @MethodSource("cases")
    void equalsUsesDeclaredFieldsOnly(Object instance, String fieldName, String alternateValue) throws Exception {
        Object other = instance;
        assertThat(instance).isEqualTo(other);

        var field = instance.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        Object copy = instance.getClass().getDeclaredConstructor().newInstance();
        for (var f : instance.getClass().getDeclaredFields()) {
            if (f.isSynthetic() || java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                continue;
            }
            f.setAccessible(true);
            f.set(copy, f.get(instance));
        }
        field.set(copy, alternateValue);
        assertThat(instance).isNotEqualTo(copy);
    }
}
