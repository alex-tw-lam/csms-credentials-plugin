package io.hcs.csms.core;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.hcs.csms.core.model.CsmsSecretValue;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Spec F1 (docs/test-spec.md): payload × versionId, pairwise array generated
 * by allpairspy (tools/pairwise.py). Case order matches the spec table.
 */
class SecretReaderTest extends WireMockCsms {

    private static final String SECRET = "alpha";
    private static final String STRING_VALUE = "topsecret";
    private static final String BINARY_VALUE = "c2VjcmV0";

    /** allpairspy: string/binary × latest/v1 (the readable payloads). */
    static Stream<Arguments> readablePayloads() {
        return Stream.of(
                Arguments.of("string", "latest"), // case 1
                Arguments.of("binary", "latest"), // case 2
                Arguments.of("binary", "v1"), // case 5
                Arguments.of("string", "v1")); // case 6
    }

    @ParameterizedTest(name = "F1: payload={0} versionId={1}")
    @MethodSource("readablePayloads")
    void readByPayloadAndVersion(String payload, String versionId) {
        stubFor(get(urlEqualTo("/v1/" + PROJECT + "/secrets/" + SECRET + "/versions/" + versionId))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(versionJson(payload))));

        final CsmsSecretReader reader = new CsmsSecretReader(factory.get(config));
        final CsmsSecretValue value =
                "latest".equals(versionId) ? reader.readLatest(SECRET) : reader.read(SECRET, versionId);

        if ("string".equals(payload)) {
            assertTrue(value.hasString());
            assertFalse(value.hasBinary());
            assertEquals(STRING_VALUE, value.secretString());
            assertEquals("v2", value.versionId());
            assertEquals(List.of("SYSCURRENT"), value.versionStages());
        } else {
            assertTrue(value.hasBinary());
            assertFalse(value.hasString());
            assertEquals(BINARY_VALUE, value.secretBinary());
        }
    }

    /** F1 cases 3 & 4: neither secret_string nor secret_binary → explicit error. */
    @ParameterizedTest(name = "F1: payload=neither versionId={0} → CsmsEmptySecretException")
    @MethodSource("neitherPayloads")
    void neitherPayloadIsEmptySecret(String versionId) {
        stubFor(get(urlEqualTo("/v1/" + PROJECT + "/secrets/" + SECRET + "/versions/" + versionId))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(versionJson("neither"))));

        final CsmsSecretReader reader = new CsmsSecretReader(factory.get(config));
        final CsmsAccessException e = assertThrows(CsmsEmptySecretException.class, () -> {
            if ("latest".equals(versionId)) {
                reader.readLatest(SECRET);
            } else {
                reader.read(SECRET, versionId);
            }
        });
        assertTrue(e.getMessage().contains(SECRET));
    }

    static Stream<Arguments> neitherPayloads() {
        return Stream.of(Arguments.of("latest"), Arguments.of("v1"));
    }

    /** Single-factor additions: HTTP errors wrap with the status code. */
    @Test
    void http404IsWrappedWithStatus() {
        stubFor(get(urlEqualTo("/v1/" + PROJECT + "/secrets/missing/versions/latest"))
                .willReturn(aResponse()
                        .withStatus(404)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error_msg\":\"secret does not exist\"}")));

        final CsmsAccessException e = assertThrows(
                CsmsAccessException.class, () -> new CsmsSecretReader(factory.get(config)).readLatest("missing"));
        assertTrue(e.getMessage().contains("404"));
    }

    @Test
    void http403IsWrappedWithStatus() {
        stubFor(get(urlEqualTo("/v1/" + PROJECT + "/secrets/alpha/versions/latest"))
                .willReturn(aResponse()
                        .withStatus(403)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error_msg\":\"denied\"}")));

        final CsmsAccessException e = assertThrows(
                CsmsAccessException.class, () -> new CsmsSecretReader(factory.get(config)).readLatest("alpha"));
        assertTrue(e.getMessage().contains("403"));
    }

    private static String versionJson(String payload) {
        final String value = switch (payload) {
            case "string" -> ",\n    \"secret_string\": \"" + STRING_VALUE + "\"";
            case "binary" -> ",\n    \"secret_binary\": \"" + BINARY_VALUE + "\"";
            default -> "";
        };
        return """
                {"version":{
                    "version_metadata":{"id":"v2","create_time":1700000000000,
                                        "kms_key_id":"kms-1","secret_name":"alpha",
                                        "version_stages":["SYSCURRENT"]}%s}}
                """.formatted(value);
    }
}
