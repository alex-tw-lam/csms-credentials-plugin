package io.hcs.csms.core.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Spec F6 (docs/test-spec.md): name transformation behaviours.
 */
class NameTransformerTest {

    @Test
    void identityPassesTheNameThrough() {
        assertEquals("abc", NameTransformer.identity().apply("abc"));
    }

    @ParameterizedTest(name = "F6: removePrefix(\"{0}\").apply(\"{1}\") == \"{2}\"")
    @CsvSource({
        "'jenkins/', 'jenkins/x',      x",
        "'jenkins/', 'other/x',       other/x",
        "'abc',      'abc',           ''",
        "'',         'whatever',      whatever"
    })
    void removePrefixBehaviours(String prefix, String name, String expected) {
        assertEquals(expected, NameTransformer.removePrefix(prefix).apply(name));
    }

    @Test
    void removePrefixesPicksTheLongestMatchingPrefix() {
        assertEquals(
                "x",
                NameTransformer.removePrefixes(List.of("a", "a/b", "a/b/c/")).apply("a/b/c/x"));
    }

    @Test
    void removePrefixesWithNoMatchReturnsTheName() {
        assertEquals("z", NameTransformer.removePrefixes(List.of("a", "b")).apply("z"));
    }

    @Test
    void removePrefixesWithEmptyListReturnsTheName() {
        assertEquals("x", NameTransformer.removePrefixes(List.of()).apply("x"));
    }
}
