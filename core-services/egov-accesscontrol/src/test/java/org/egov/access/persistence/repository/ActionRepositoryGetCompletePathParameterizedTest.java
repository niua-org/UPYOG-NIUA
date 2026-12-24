package org.egov.access.persistence.repository;

import org.egov.access.web.contract.action.Module;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class ActionRepositoryGetCompletePathParameterizedTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;
    @Mock
    private RestTemplate restTemplate;

    private ActionRepository repository;

    @BeforeEach
    void setUp() {
        repository = new ActionRepository(jdbcTemplate, restTemplate,
                "[?(@.rolecode IN [$rolecode])]",
                "[?(@.id IN [$actionid] && @.enabled == $enabled)]",
                "[?(@.id IN [$actionid])]",
                "http://mdms/",
                "$.MdmsRes.ACCESSCONTROL.roleactions",
                "$.MdmsRes.ACCESSCONTROL.actions",
                "ACCESSCONTROL-ROLEACTIONS",
                "ACCESSCONTROL-ACTIONS-TEST",
                "ACCESSCONTROL-ACTIONS",
                "roleactions",
                "actions",
                "$.MdmsRes.ACCESSCONTROL-ACTIONS-TEST.");
    }

    static Stream<Arguments> rootAttachCases() {
        return Stream.of(
                Arguments.of("skips root when child has no parent", "", null, "Leaf"),
                Arguments.of("attaches root when parent module is empty string", "", "1", "Root.Leaf"),
                Arguments.of("attaches root when root parent module is null", null, "1", "Root.Leaf"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rootAttachCases")
    void getCompletePathRootAttachVariants(String scenario, String rootParentModule, String leafParentModule,
            String expected) {
        Module root = new Module();
        root.setId(1L);
        root.setName("Root");
        root.setParentModule(rootParentModule);
        Module leaf = new Module();
        leaf.setId(2L);
        leaf.setName("Leaf");
        leaf.setParentModule(leafParentModule);
        String path = ReflectionTestUtils.invokeMethod(repository, "getCompletePath", leaf, "Leaf",
                List.of(root, leaf));
        assertThat(path).isEqualTo(expected);
    }
}