package io.hcs.csms.core.model;

import com.huaweicloud.sdk.csms.v1.model.ActionResources;
import com.huaweicloud.sdk.csms.v1.model.Secret;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Vendor-neutral secret metadata as used by the Jenkins adapter:
 * name, id, state, description and (when listed via the tag-filter API) the secret's tags.
 */
public record CsmsSecretSummary(String name, String id, String state, String description,
                                Map<String, String> tags) {

    /**
     * From the resource_instances/action listing, which inlines tags.
     */
    public static CsmsSecretSummary fromListing(ActionResources resource) {
        final Secret detail = resource.getResourceDetail();
        final String name = detail != null && detail.getName() != null ? detail.getName() : resource.getResourceName();

        final Map<String, String> tags = new LinkedHashMap<>();
        if (resource.getTags() != null) {
            resource.getTags().forEach(tag -> tags.put(tag.getKey(), tag.getValue()));
        }

        return new CsmsSecretSummary(
                name,
                resource.getResourceId(),
                detail != null ? detail.getState() : null,
                detail != null ? detail.getDescription() : null,
                Collections.unmodifiableMap(tags));
    }

    /**
     * From the plain ListSecrets listing, which does not return tags.
     */
    public static CsmsSecretSummary fromListing(Secret secret) {
        return new CsmsSecretSummary(
                secret.getName(),
                secret.getId(),
                secret.getState(),
                secret.getDescription(),
                Collections.emptyMap());
    }

    public static List<CsmsSecretSummary> fromListings(List<ActionResources> resources) {
        return resources.stream().map(CsmsSecretSummary::fromListing).toList();
    }

    public String tag(String key) {
        return tags.get(key);
    }
}
