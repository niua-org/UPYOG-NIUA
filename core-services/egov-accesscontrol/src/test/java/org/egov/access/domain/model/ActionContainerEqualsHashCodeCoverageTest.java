package org.egov.access.domain.model;

import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.egov.access.testsupport.EqualsBranchCoverageHelper.coverEquals;
import static org.egov.access.testsupport.EqualsBranchCoverageHelper.coverHashCodeNullField;

import java.lang.reflect.Field;

public class ActionContainerEqualsHashCodeCoverageTest {

    @Test
    public void actionContainerEqualsAndHashCodeAllBranches() {
        ActionContainer left = container("/a", "/r");
        assertThat(left.equals(left)).isTrue();
        assertThat(left).isEqualTo(left);

        ActionContainer right = container("/a", "/r");
        assertThat(left).isEqualTo(right);
        assertThat(left.hashCode()).isEqualTo(right.hashCode());
        assertThat(left.equals(null)).isFalse();
        assertThat(left.equals("other")).isFalse();

        ActionContainer urisNull = new ActionContainer();
        urisNull.setUris(null);
        ActionContainer urisNullPeer = new ActionContainer();
        urisNullPeer.setUris(null);
        assertThat(urisNull).isEqualTo(urisNullPeer);
        assertThat(left).isNotEqualTo(urisNull);
        assertThat(urisNull).isNotEqualTo(left);

        ActionContainer regexNull = new ActionContainer();
        regexNull.setRegexUris(null);
        ActionContainer regexNullPeer = new ActionContainer();
        regexNullPeer.setRegexUris(null);
        assertThat(regexNull).isEqualTo(regexNullPeer);
        assertThat(left).isNotEqualTo(regexNull);
        assertThat(regexNull).isNotEqualTo(left);

        coverHashCodeNullField(() -> container("/a", "/r"), c -> c.setUris(null));
        coverHashCodeNullField(() -> container("/a", "/r"), c -> c.setRegexUris(null));

        ActionContainer bothNullHashes = new ActionContainer();
        bothNullHashes.setUris(null);
        bothNullHashes.setRegexUris(null);
        ActionContainer bothNullHashesPeer = new ActionContainer();
        bothNullHashesPeer.setUris(null);
        bothNullHashesPeer.setRegexUris(null);
        assertThat(bothNullHashes.hashCode()).isEqualTo(bothNullHashesPeer.hashCode());

        try {
            Field urisField = ActionContainer.class.getDeclaredField("uris");
            coverEquals(() -> container("/a", "/r"), c -> c.setUris(null), urisField);
            Field regexField = ActionContainer.class.getDeclaredField("regexUris");
            coverEquals(() -> container("/a", "/r"), c -> c.setRegexUris(null), regexField);
        } catch (NoSuchFieldException ex) {
            throw new IllegalStateException(ex);
        }

        ActionContainer diffUris = container("/b", "/r");
        assertThat(left).isNotEqualTo(diffUris);

        ActionContainer diffRegex = container("/a", "/other");
        assertThat(left).isNotEqualTo(diffRegex);

        ActionContainer emptyUris = new ActionContainer();
        ActionContainer nullUrisRight = new ActionContainer();
        nullUrisRight.setUris(null);
        assertThat(emptyUris).isNotEqualTo(nullUrisRight);
        assertThat(nullUrisRight).isNotEqualTo(emptyUris);

        ActionContainer regexNullLeft = new ActionContainer();
        regexNullLeft.setRegexUris(null);
        ActionContainer regexSetRight = container("/a", "/r");
        assertThat(regexNullLeft).isNotEqualTo(regexSetRight);
        assertThat(regexSetRight).isNotEqualTo(regexNullLeft);

        assertThat(left).isNotEqualTo(new CannotEqualActionContainer());
    }

    private static ActionContainer container(String uri, String regex) {
        ActionContainer container = new ActionContainer();
        container.getUris().add(uri);
        container.getRegexUris().add(regex);
        return container;
    }

    static final class CannotEqualActionContainer extends ActionContainer {
        @Override
        protected boolean canEqual(Object other) {
            return false;
        }
    }
}