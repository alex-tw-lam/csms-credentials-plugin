package io.hcs.csms.core;

import com.huaweicloud.sdk.core.exception.ServiceResponseException;
import com.huaweicloud.sdk.csms.v1.CsmsClient;
import com.huaweicloud.sdk.csms.v1.model.ShowSecretVersionRequest;
import com.huaweicloud.sdk.csms.v1.model.ShowSecretVersionResponse;
import com.huaweicloud.sdk.csms.v1.model.Version;
import com.huaweicloud.sdk.csms.v1.model.VersionMetadata;
import io.hcs.csms.core.model.CsmsSecretValue;

/**
 * RESOLVE phase: reads a secret version's value at call time.
 *
 * <p>Never cached by design — values exist only in memory at use time.</p>
 */
public final class CsmsSecretReader {

    /** HCS: the literal version id that addresses the latest version. */
    public static final String LATEST = "latest";

    private final CsmsClient client;

    public CsmsSecretReader(CsmsClient client) {
        this.client = client;
    }

    /** Reads the latest version (SYSCURRENT by CSMS convention). */
    public CsmsSecretValue readLatest(String secretName) {
        return read(secretName, LATEST);
    }

    /** Reads a concrete version (e.g. {@code v1}, {@code v2}). */
    public CsmsSecretValue read(String secretName, String versionId) {
        final ShowSecretVersionRequest request = new ShowSecretVersionRequest()
                .withSecretName(secretName)
                .withVersionId(versionId);
        try {
            final ShowSecretVersionResponse response = client.showSecretVersion(request);
            return toValue(secretName, response.getVersion());
        } catch (ServiceResponseException e) {
            throw CsmsSecretsListing.wrap(e);
        }
    }

    private static CsmsSecretValue toValue(String secretName, Version version) {
        if (version == null || (version.getSecretString() == null && version.getSecretBinary() == null)) {
            throw new CsmsEmptySecretException(secretName);
        }
        final VersionMetadata metadata = version.getVersionMetadata();
        return new CsmsSecretValue(
                version.getSecretString(),
                version.getSecretBinary(),
                metadata != null ? metadata.getId() : null,
                metadata != null ? metadata.getCreateTime() : null,
                metadata != null ? metadata.getKmsKeyId() : null,
                metadata != null ? metadata.getVersionStages() : null);
    }
}
