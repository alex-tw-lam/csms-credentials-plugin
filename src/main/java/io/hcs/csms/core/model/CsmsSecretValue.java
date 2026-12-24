package io.hcs.csms.core.model;

import java.util.List;

/**
 * Vendor-neutral view of one secret version (value + metadata), as returned by
 * {@code GET /v1/{project_id}/secrets/{secret_name}/versions/{version_id}}
 * with {@code version_id = "latest"} or a concrete version id.
 */
public record CsmsSecretValue(
        String secretString,
        String secretBinary,
        String versionId,
        Long createTime,
        String kmsKeyId,
        List<String> versionStages) {

    public boolean hasString() {
        return secretString != null;
    }

    public boolean hasBinary() {
        return secretBinary != null;
    }
}
