package io.hcs.csms.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.huaweicloud.sdk.csms.v1.CsmsClient;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Spec F4 (client cache key) and F5 (config validation).
 */
class ClientFactoryTest extends WireMockCsms {

    /** F4: change exactly one field → new client; unchanged → same instance. */
    @ParameterizedTest(name = "F4: changed field = {0}")
    @MethodSource("singleFieldChanges")
    void changedFieldRebuildsTheClient(UnaryOperator<CsmsClientConfig> mutation) {
        final CsmsClient original = factory.get(config);
        final CsmsClient rebuilt = factory.get(mutation.apply(config));

        assertInstanceOf(CsmsClient.class, original);
        assertNotSame(original, rebuilt);
    }

    static Stream<UnaryOperator<CsmsClientConfig>> singleFieldChanges() {
        // F4 #2..#7: exactly one field differs each time (no-change case is F4 #1,
        // covered by unchangedConfigReusesSameClient)
        return Stream.of(
                c -> new CsmsClientConfig(
                        "http://otherhost:1",
                        c.projectId(),
                        c.accessKey(),
                        c.secretKey(),
                        c.ignoreSslVerification(),
                        c.readTimeoutMs()),
                c -> new CsmsClientConfig(
                        c.endpoint(),
                        "other-project",
                        c.accessKey(),
                        c.secretKey(),
                        c.ignoreSslVerification(),
                        c.readTimeoutMs()),
                c -> new CsmsClientConfig(
                        c.endpoint(),
                        c.projectId(),
                        "OTHERAK",
                        c.secretKey(),
                        c.ignoreSslVerification(),
                        c.readTimeoutMs()),
                c -> new CsmsClientConfig(
                        c.endpoint(),
                        c.projectId(),
                        c.accessKey(),
                        "OTHERSK",
                        c.ignoreSslVerification(),
                        c.readTimeoutMs()),
                c -> new CsmsClientConfig(
                        c.endpoint(), c.projectId(), c.accessKey(), c.secretKey(), true, c.readTimeoutMs()),
                c -> new CsmsClientConfig(
                        c.endpoint(), c.projectId(), c.accessKey(), c.secretKey(), c.ignoreSslVerification(), 9999));
    }

    @Test
    void unchangedConfigReusesSameClient() {
        assertSame(factory.get(config), factory.get(config));
    }

    /**
     * F4 #8: single-slot cache (mirrors the AWS provider's ClientCache) — a config
     * is reused only while it stays current; flipping away and back rebuilds.
     */
    @Test
    void togglingConfigsKeepsOneSlotAndRebuildsOnFlipBack() {
        final CsmsClientConfig other = new CsmsClientConfig(
                config.endpoint(),
                "other-project",
                config.accessKey(),
                config.secretKey(),
                config.ignoreSslVerification(),
                config.readTimeoutMs());

        final CsmsClient a1 = factory.get(config);
        assertSame(a1, factory.get(config)); // current config reuses
        final CsmsClient b1 = factory.get(other);
        assertNotSame(a1, b1); // change rebuilds
        final CsmsClient a2 = factory.get(config);
        assertNotSame(a1, a2); // flip-back rebuilds (single slot, not a map)
        assertSame(a2, factory.get(config)); // and then reuses again
    }

    // ------------------------------------------------------------------ F5

    @ParameterizedTest(name = "F5: blank {0}")
    @MethodSource("blankFields")
    void blankFieldIsRejected(String field, boolean expectFailure) {
        if (expectFailure) {
            assertThrows(IllegalArgumentException.class, () -> blankConfig(field));
        } else {
            blankConfig(field);
        }
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> blankFields() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("endpoint", true),
                org.junit.jupiter.params.provider.Arguments.of("projectId", true),
                org.junit.jupiter.params.provider.Arguments.of("accessKey", true),
                org.junit.jupiter.params.provider.Arguments.of("secretKey", true));
    }

    private static CsmsClientConfig blankConfig(String field) {
        return new CsmsClientConfig(
                "endpoint".equals(field) ? "" : "http://x",
                "projectId".equals(field) ? null : "p",
                "accessKey".equals(field) ? " " : "ak",
                "secretKey".equals(field) ? "" : "sk",
                false,
                1000);
    }

    @Test
    void toStringNeverLeaksTheSecretKey() {
        assertTrue(config.toString().contains("secretKey=***"));
        assertTrue(!config.toString().contains("SKTEST"));
    }

    /** equals/hashCode contract — the factory compares configs, so the pair must stay consistent. */
    @Test
    void equalConfigsHaveEqualHashCodes() {
        final CsmsClientConfig copy = new CsmsClientConfig(
                config.endpoint(),
                config.projectId(),
                config.accessKey(),
                config.secretKey(),
                config.ignoreSslVerification(),
                config.readTimeoutMs());

        assertEquals(config, copy);
        assertEquals(config.hashCode(), copy.hashCode());
    }
}
