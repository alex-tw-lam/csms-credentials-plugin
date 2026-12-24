package io.hcs.csms.core;

import com.huaweicloud.sdk.core.exception.ServiceResponseException;
import com.huaweicloud.sdk.csms.v1.CsmsClient;
import com.huaweicloud.sdk.csms.v1.model.ListSecretsRequest;
import com.huaweicloud.sdk.csms.v1.model.ListSecretsResponse;
import io.hcs.csms.core.model.CsmsSecretSummary;
import java.util.ArrayList;
import java.util.List;

/**
 * LIST phase: paginates {@code GET /v1/{project_id}/secrets}.
 *
 * <p>Metadata only — the HCS ListSecrets API never returns secret values.</p>
 */
public final class CsmsSecretsListing {

    /** HCS default page size. */
    public static final int DEFAULT_PAGE_SIZE = 50;

    private final CsmsClient client;
    private final int pageSize;

    public CsmsSecretsListing(CsmsClient client) {
        this(client, DEFAULT_PAGE_SIZE);
    }

    public CsmsSecretsListing(CsmsClient client, int pageSize) {
        this.client = client;
        this.pageSize = pageSize;
    }

    /** Lists every secret in the project, following the marker until the page ends. */
    public List<CsmsSecretSummary> listAll() {
        final List<CsmsSecretSummary> all = new ArrayList<>();
        String marker = null;
        while (true) {
            final ListSecretsResponse page = listPage(marker);
            if (page.getSecrets() != null) {
                page.getSecrets().stream().map(CsmsSecretSummary::fromListing).forEach(all::add);
            }
            final String nextMarker =
                    page.getPageInfo() != null ? page.getPageInfo().getNextMarker() : null;
            if (nextMarker == null || nextMarker.isEmpty()) {
                return all;
            }
            marker = nextMarker;
        }
    }

    /** One page; pass a {@code null} marker for the first page. */
    public ListSecretsResponse listPage(String marker) {
        final ListSecretsRequest request = new ListSecretsRequest().withLimit(String.valueOf(pageSize));
        if (marker != null) {
            request.withMarker(marker);
        }
        try {
            return client.listSecrets(request);
        } catch (ServiceResponseException e) {
            throw wrap(e);
        }
    }

    static CsmsAccessException wrap(ServiceResponseException e) {
        return new CsmsAccessException(
                "CSMS API error: HTTP " + e.getHttpStatusCode() + " " + e.getErrorCode() + " — " + e.getMessage(), e);
    }
}
