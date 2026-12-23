package io.jenkins.plugins.credentials.csms.factory;

import com.cloudbees.plugins.credentials.common.StandardCredentials;
import io.hcs.csms.core.CsmsSecretReader;
import io.hcs.csms.core.model.CsmsSecretSummary;
import io.hcs.csms.core.transform.NameTransformer;
import io.jenkins.plugins.credentials.csms.factory.string.CsmsStringCredentials;
import io.jenkins.plugins.credentials.csms.factory.username_password.CsmsUsernamePasswordCredentials;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec P1 (docs/test-spec.md): state × type × username × prefix, pairwise array
 * by allpairspy (tools/pairwise.py). Headless — values are lazy, so the reader
 * is never touched during factory selection.
 */
class CsmsCredentialFactoryTest {

    /** Raw secret name; the "match" prefix level strips "jenkins/" from it. */
    private static final String NAME = "prod-db";

    static Stream<Arguments> p1Pairwise() {
        // allpairspy output for {state × type × username × prefix}
        return Stream.of(
                Arguments.of("ENABLED", "string", "present", "none"),
                Arguments.of("DISABLED", "usernamePassword", "absent", "none"),
                Arguments.of("null", "missing", "absent", "match"),
                Arguments.of("null", "unknown", "present", "none"),
                Arguments.of("DISABLED", "unknown", "present", "match"),
                Arguments.of("ENABLED", "missing", "present", "none"),
                Arguments.of("ENABLED", "usernamePassword", "present", "match"),
                Arguments.of("ENABLED", "unknown", "absent", "none"),
                Arguments.of("DISABLED", "string", "absent", "match"),
                Arguments.of("null", "string", "present", "none"),
                Arguments.of("null", "usernamePassword", "present", "none"),
                Arguments.of("DISABLED", "missing", "present", "none"));
    }

    @ParameterizedTest(name = "P1 #{index}: state={0} type={1} username={2} prefix={3}")
    @MethodSource("p1Pairwise")
    void createFollowsTheSpec(String state, String type, String username, String prefix) {
        final boolean prefixMatch = "match".equals(prefix);
        final CsmsCredentialFactory factory = new CsmsCredentialFactory(
                prefixMatch ? NameTransformer.removePrefix("jenkins/") : NameTransformer.identity(),
                new CsmsSecretReader(null));

        final String secretName = prefixMatch ? "jenkins/" + NAME : NAME;
        final Optional<StandardCredentials> credential =
                factory.create(summary(secretName, state, type, username));

        final boolean expectString =
                !"DISABLED".equals(state) && "string".equals(type);
        final boolean expectUsernamePassword =
                !"DISABLED".equals(state) && "usernamePassword".equals(type) && "present".equals(username);

        if (expectString) {
            final var c = (CsmsStringCredentials) credential.orElseThrow();
            assertEquals(NAME, c.getId());
            assertEquals("desc of " + secretName, c.getDescription());
        } else if (expectUsernamePassword) {
            final var c = (CsmsUsernamePasswordCredentials) credential.orElseThrow();
            assertEquals(NAME, c.getId());
            assertEquals("ci-bot", c.getUsername());
        } else {
            assertTrue(credential.isEmpty(), "expected no credential for " + type + "/" + state);
        }
    }

    private static CsmsSecretSummary summary(String name, String state, String type, String username) {
        final Map<String, String> tags = new HashMap<>();
        if (!"missing".equals(type)) {
            tags.put(Tags.type, type);
        }
        if ("present".equals(username)) {
            tags.put(Tags.username, "ci-bot");
        }
        // the "null" factor level means the API omitted the state field
        final String stateValue = "null".equals(state) ? null : state;
        return new CsmsSecretSummary(name, "id-" + name, stateValue, "desc of " + name, tags);
    }
}
