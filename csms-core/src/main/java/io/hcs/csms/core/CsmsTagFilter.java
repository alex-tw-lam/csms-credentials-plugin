package io.hcs.csms.core;

import com.huaweicloud.sdk.csms.v1.CsmsClient;
import com.huaweicloud.sdk.csms.v1.model.ListResourceInstancesRequest;
import com.huaweicloud.sdk.csms.v1.model.ListResourceInstancesRequestBody;
import com.huaweicloud.sdk.csms.v1.model.ListResourceInstancesResponse;
import com.huaweicloud.sdk.csms.v1.model.Tag;
import io.hcs.csms.core.model.CsmsSecretSummary;
import io.hcs.csms.core.model.CsmsTagPair;

import java.util.ArrayList;
import java.util.List;

/**
 * Tag-driven discovery via {@code POST /v1/{project_id}/csms/resource_instances/action}.
 *
 * <p>HCS ListSecrets has no inline filters (unlike AWS), so tag-based selection goes through
 * this API. Its response also inlines each secret's tags — the only single-call way to obtain
 * metadata + tags together, which is why the Jenkins provider lists through it.</p>
 */
public final class CsmsTagFilter {

    /** HCS documents limit 1–1000 for action=filter. */
    public static final int MAX_LIMIT = 1000;

    private final CsmsClient client;

    public CsmsTagFilter(CsmsClient client) {
        this.client = client;
    }

    /**
     * Lists secrets matching the given tag pairs (AND across pairs, OR across the values of one pair;
     * at most 10 pairs). Pass {@code null} pairs (or an empty list) to list every secret — with tags.
     */
    public List<CsmsSecretSummary> listMatching(List<CsmsTagPair> pairs, Integer limit) {
        final ListResourceInstancesRequestBody body = new ListResourceInstancesRequestBody()
                .withAction("filter");
        if (pairs != null && !pairs.isEmpty()) {
            final List<Tag> tags = new ArrayList<>();
            for (CsmsTagPair pair : pairs) {
                tags.add(new Tag().withKey(pair.key()).withValues(pair.values()));
            }
            body.withTags(tags);
        }
        if (limit != null && limit > 0) {
            // HCS accepts 1–1000; a non-positive limit is treated as unset (C1)
            body.withLimit(String.valueOf(Math.min(limit, MAX_LIMIT)));
        }

        final ListResourceInstancesRequest request = new ListResourceInstancesRequest()
                .withResourceInstances("resource_instances")
                .withBody(body);

        try {
            final ListResourceInstancesResponse response = client.listResourceInstances(request);
            if (response.getResources() == null) {
                return List.of();
            }
            return CsmsSecretSummary.fromListings(response.getResources());
        } catch (com.huaweicloud.sdk.core.exception.ServiceResponseException e) {
            throw CsmsSecretsListing.wrap(e);
        }
    }

    /** Every secret in the project, with tags. */
    public List<CsmsSecretSummary> listAll() {
        return listMatching(null, MAX_LIMIT);
    }
}
