package io.hcs.csms.core;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.huaweicloud.sdk.csms.v1.model.ListSecretsResponse;
import io.hcs.csms.core.model.CsmsSecretSummary;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Spec F3 (docs/test-spec.md): pages × next_marker × secrets.
 */
class SecretsListingTest extends WireMockCsms {

    private static final String PATH = "/v1/" + PROJECT + "/secrets";

    /** F3 #2: two pages, marker carries over. */
    @Test
    void listsAllSecretsAcrossMarkerPaginatedPages() {
        pageStub(null, "alpha", secretJson("alpha", "ENABLED", "first"));
        pageStub("alpha", "", secretJson("beta", "DISABLED", "second"));

        final List<CsmsSecretSummary> secrets = new CsmsSecretsListing(factory.get(config)).listAll();

        assertEquals(2, secrets.size());
        assertEquals("alpha", secrets.get(0).name());
        assertEquals("ENABLED", secrets.get(0).state());
        assertEquals("beta", secrets.get(1).name());
        verify(2, getRequestedFor(urlPathEqualTo(PATH)));
    }

    /** F3 #3: three pages. */
    @Test
    void listsAllSecretsAcrossThreePages() {
        pageStub(null, "a", secretJson("a", "ENABLED", null));
        pageStub("a", "b", secretJson("b", "ENABLED", null));
        pageStub("b", "", secretJson("c", "ENABLED", null));

        final List<CsmsSecretSummary> secrets = new CsmsSecretsListing(factory.get(config)).listAll();

        assertEquals(
                List.of("a", "b", "c"),
                secrets.stream().map(CsmsSecretSummary::name).toList());
        verify(3, getRequestedFor(urlPathEqualTo(PATH)));
    }

    /** F3 #1: single page, two items. */
    @Test
    void singlePageTwoSecrets() {
        pageStub(null, "", secretJson("alpha", "ENABLED", "first") + "," + secretJson("beta", "ENABLED", "second"));

        final List<CsmsSecretSummary> secrets = new CsmsSecretsListing(factory.get(config)).listAll();

        assertEquals(2, secrets.size());
        assertEquals("first", secrets.get(0).description());
        verify(1, getRequestedFor(urlPathEqualTo(PATH)));
    }

    /** F3 #4: page_info.next_marker absent (null) with empty secrets → stop after one call. */
    @Test
    void missingNextMarkerStopsAfterFirstPage() {
        stubFor(get(urlPathEqualTo(PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"secrets\":[],\"page_info\":{\"current_count\":0}}")));

        assertEquals(List.of(), new CsmsSecretsListing(factory.get(config)).listAll());
        verify(1, getRequestedFor(urlPathEqualTo(PATH)));
    }

    /** F3 #5: secrets array absent entirely (NPE-safe). */
    @Test
    void missingSecretsArrayYieldsEmptyResult() {
        stubFor(get(urlPathEqualTo(PATH))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"page_info\":{\"next_marker\":\"\",\"current_count\":0}}")));

        assertEquals(List.of(), new CsmsSecretsListing(factory.get(config)).listAll());
    }

    /** F3 #6: HTTP error wraps into CsmsAccessException with the status code. */
    @Test
    void wrapsHttpErrorsIntoCsmsAccessException() {
        stubFor(get(urlPathEqualTo(PATH))
                .willReturn(aResponse()
                        .withStatus(403)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error_msg\":\"denied\"}")));

        final CsmsAccessException e = org.junit.jupiter.api.Assertions.assertThrows(
                CsmsAccessException.class, () -> new CsmsSecretsListing(factory.get(config)).listAll());
        assertTrue(e.getMessage().contains("403"));
    }

    /** Extra invariant from F3: every request is AK/SK-signed (Authorization + X-Sdk-Date). */
    @Test
    void everyRequestCarriesSignatureHeaders() {
        pageStub(null, "", secretJson("alpha", "ENABLED", null));

        new CsmsSecretsListing(factory.get(config)).listAll();

        verify(getRequestedFor(urlPathEqualTo(PATH))
                .withQueryParam("limit", equalTo("50"))
                .withHeader("Authorization", matching("SDK-HMAC-SHA256.+"))
                .withHeader("X-Sdk-Date", matching(".+")));
    }

    /**
     * F3 #7: the escape hatch that replaced the deleted listPageRaw (see the AWS
     * cross-check in docs/test-spec.md) — listPage returns the SDK response
     * directly, so fields the summary does not model stay reachable.
     */
    @Test
    void listPageExposesRawSdkFieldsTheSummaryDoesNotModel() {
        pageStub(null, "", """
                {"id":"id-alpha","name":"alpha","state":"ENABLED","description":"",
                 "kms_key_id":"kms-xyz","create_time":1700000000000}
                """);

        final ListSecretsResponse page = new CsmsSecretsListing(factory.get(config)).listPage(null);

        assertEquals("kms-xyz", page.getSecrets().get(0).getKmsKeyId());
        assertEquals(1700000000000L, page.getSecrets().get(0).getCreateTime().longValue());
    }

    // ------------------------------------------------------------------ helpers

    private void pageStub(String marker, String nextMarker, String secretJson) {
        var stub = get(urlPathEqualTo(PATH)).withQueryParam("limit", equalTo("50"));
        if (marker != null) {
            stub = stub.withQueryParam("marker", equalTo(marker));
        }
        stubFor(stub.willReturn(aResponse()
                .withStatus(200)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                        {"secrets":[%s],
                         "page_info":{"next_marker":"%s","current_count":1}}
                        """.formatted(secretJson, nextMarker))));
    }

    private static String secretJson(String name, String state, String description) {
        return "{\"id\":\"id-%s\",\"name\":\"%s\",\"state\":\"%s\",\"description\":\"%s\"}"
                .formatted(name, name, state, description == null ? "" : description);
    }
}
