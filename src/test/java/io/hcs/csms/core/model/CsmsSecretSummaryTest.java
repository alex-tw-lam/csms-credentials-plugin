package io.hcs.csms.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.huaweicloud.sdk.csms.v1.model.ActionResources;
import com.huaweicloud.sdk.csms.v1.model.Secret;
import com.huaweicloud.sdk.csms.v1.model.TagItem;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Spec F8 (docs/test-spec.md): fromListing(ActionResources) — detail × tags,
 * pairwise array by allpairspy. Pure in-memory mapping: no WireMock needed.
 */
class CsmsSecretSummaryTest {

    static Stream<Arguments> f8Pairwise() {
        return Stream.of(
                Arguments.of("full", "present"),
                Arguments.of("null", "present"),
                Arguments.of("name-null", "present"),
                Arguments.of("name-null", "absent"),
                Arguments.of("null", "absent"),
                Arguments.of("full", "absent"));
    }

    @ParameterizedTest(name = "F8: detail={0} tags={1}")
    @MethodSource("f8Pairwise")
    void fromListingMapsDetailAndTags(String detailKind, String tagsKind) {
        final Secret detail = switch (detailKind) {
            case "full" ->
                new Secret()
                        .withId("id-a")
                        .withName("alpha")
                        .withState("ENABLED")
                        .withDescription("first");
            case "null" -> null;
            case "name-null" -> new Secret().withId("id-a").withState("ENABLED");
            default -> throw new IllegalArgumentException(detailKind);
        };
        final List<TagItem> tags = "present".equals(tagsKind)
                ? List.of(
                        new TagItem().withKey("k1").withValue("v1"),
                        new TagItem().withKey("k2").withValue("v2"))
                : null;

        final ActionResources resource = new ActionResources()
                .withResourceId("id-a")
                .withResourceName("alpha")
                .withResourceDetail(detail)
                .withTags(tags);

        final CsmsSecretSummary summary = CsmsSecretSummary.fromListing(resource);

        assertEquals("alpha", summary.name()); // full → detail name; others → resourceName fallback
        assertEquals("id-a", summary.id());
        // state/description follow the detail object when it exists at all,
        // regardless of whether the detail carries a name
        assertEquals("null".equals(detailKind) ? null : "ENABLED", summary.state());
        assertEquals("full".equals(detailKind) ? "first" : null, summary.description());
        if ("present".equals(tagsKind)) {
            assertEquals(Map.of("k1", "v1", "k2", "v2"), summary.tags());
            assertEquals("v1", summary.tag("k1"));
        } else {
            assertTrue(summary.tags().isEmpty());
        }
    }
}
