package org.egov.access.testsupport;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises Lombok-generated {@code equals}/{@code hashCode} branches (null vs non-null per field).
 */
public final class EqualsBranchCoverageHelper {

    private EqualsBranchCoverageHelper() {
    }

    public static <T> void coverEquals(Supplier<T> fullInstance, Consumer<T> nullOutField) {
        T left = fullInstance.get();
        T right = fullInstance.get();
        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());
        assertThat(left).isNotEqualTo(null);
        assertThat(left).isNotEqualTo("not-" + left.getClass().getSimpleName());

        T bothNullField = fullInstance.get();
        nullOutField.accept(bothNullField);
        T bothNullFieldOther = fullInstance.get();
        nullOutField.accept(bothNullFieldOther);
        assertThat(bothNullField).isEqualTo(bothNullFieldOther);

        T rightNull = fullInstance.get();
        nullOutField.accept(rightNull);
        assertThat(left).isNotEqualTo(rightNull);
        assertThat(rightNull).isNotEqualTo(left);

        T leftNull = fullInstance.get();
        nullOutField.accept(leftNull);
        T rightSet = fullInstance.get();
        assertThat(leftNull).isNotEqualTo(rightSet);
        assertThat(rightSet).isNotEqualTo(leftNull);
    }

    public static <T> void coverEqualsForFields(Supplier<T> fullInstance, List<FieldCoverage<T>> fields) {
        for (FieldCoverage<T> coverage : fields) {
            coverFieldDifference(fullInstance, coverage.mutateToDifferentValue());
            if (coverage.nullOutField() != null) {
                coverEquals(fullInstance, coverage.nullOutField());
                coverHashCodeNullField(fullInstance, coverage.nullOutField());
            }
        }
    }

    public static <T> void coverHashCodeNullField(Supplier<T> fullInstance, Consumer<T> nullOutField) {
        T leftNull = fullInstance.get();
        nullOutField.accept(leftNull);
        T rightNull = fullInstance.get();
        nullOutField.accept(rightNull);
        assertThat(leftNull.hashCode()).isEqualTo(rightNull.hashCode());

        T full = fullInstance.get();
        assertThat(full.hashCode()).isNotEqualTo(leftNull.hashCode());
    }

    public static <T> void coverFieldDifference(Supplier<T> fullInstance, Consumer<T> mutateToDifferent) {
        T left = fullInstance.get();
        T different = fullInstance.get();
        mutateToDifferent.accept(different);
        assertThat(left).isNotEqualTo(different);
        assertThat(different).isNotEqualTo(left);
    }

    public record FieldCoverage<T>(Field field, Consumer<T> nullOutField, Consumer<T> mutateToDifferentValue) {
        public static <T> FieldCoverage<T> of(Class<T> type, String fieldName, Consumer<T> nullOut,
                Consumer<T> mutate) {
            try {
                Field field = type.getDeclaredField(fieldName);
                return new FieldCoverage<>(field, nullOut, mutate);
            } catch (NoSuchFieldException ex) {
                throw new IllegalArgumentException(ex);
            }
        }

        public static <T> List<FieldCoverage<T>> allNullable(Class<T> type, Supplier<T> full,
                List<String> fieldNames, Consumer<T> nullOutFactory) {
            List<FieldCoverage<T>> list = new ArrayList<>();
            for (String name : fieldNames) {
                list.add(FieldCoverage.of(type, name, nullOutFactory, t -> {
                    // mutate implemented per call site via overload
                }));
            }
            return list;
        }
    }
}