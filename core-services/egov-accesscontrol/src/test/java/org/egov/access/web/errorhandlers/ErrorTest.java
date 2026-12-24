package org.egov.access.web.errorhandlers;

import org.egov.common.contract.response.ErrorField;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class ErrorTest {

    @Test
    public void builderAndMutatorsCoverErrorModel() {
        ErrorField field = ErrorField.builder().code("c").message("m").field("f").build();
        Error error = new Error();
        error.setCode(400);
        error.setMessage("msg");
        error.setDescription("desc");
        error.setErrorFields(List.of(field));
        error.getFields().put("k", "v");

        Error built = Error.builder()
                .code(401)
                .message("built")
                .description("d")
                .errorFields(List.of(field))
                .fields(new java.util.LinkedHashMap<>(Map.of("f", "v")))
                .build();

        assertThat(built).returns(401, Error::getCode).returns("built", Error::getMessage);

        assertThat(error).returns(400, Error::getCode)
                .returns("msg", Error::getMessage)
                .returns("desc", Error::getDescription);
        assertThat(error.getErrorFields()).containsExactly(field);
        assertThat(error.getFields()).containsEntry("k", "v");

        error.setCode(500);
        error.setMessage("other");
        error.setDescription("d2");
        error.setErrorFields(List.of());
        assertThat(error.getCode()).isEqualTo(500);
    }

    @Test
    public void noArgsConstructorInitializesFieldsMap() {
        Error error = new Error();
        error.setFields(Map.of("a", 1));
        assertThat(error.getFields()).containsEntry("a", 1);
    }
}