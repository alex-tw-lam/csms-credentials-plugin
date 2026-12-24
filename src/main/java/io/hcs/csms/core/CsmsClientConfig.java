package io.hcs.csms.core;

/**
 * Immutable connection settings for the HCS CSMS v1 API.
 *
 * <p>Two configs that {@link #equals} each other share the same underlying SDK client
 * (see {@link CsmsClientFactory}); any change produces a fresh client.</p>
 */
public final class CsmsClientConfig {

    private final String endpoint;
    private final String projectId;
    private final String accessKey;
    private final String secretKey;
    private final boolean ignoreSslVerification;
    private final int readTimeoutMs;

    public CsmsClientConfig(
            String endpoint,
            String projectId,
            String accessKey,
            String secretKey,
            boolean ignoreSslVerification,
            int readTimeoutMs) {
        this.endpoint = requireNonBlank(endpoint, "endpoint");
        this.projectId = requireNonBlank(projectId, "projectId");
        this.accessKey = requireNonBlank(accessKey, "accessKey");
        this.secretKey = requireNonBlank(secretKey, "secretKey");
        this.ignoreSslVerification = ignoreSslVerification;
        this.readTimeoutMs = readTimeoutMs;
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    /** e.g. {@code https://csms-scc-apig.<region0_id>.<external_global_domain_name>} */
    public String endpoint() {
        return endpoint;
    }

    public String projectId() {
        return projectId;
    }

    public String accessKey() {
        return accessKey;
    }

    public String secretKey() {
        return secretKey;
    }

    /** Accept HCS-internal CA certificates without installing them into the JVM trust store. */
    public boolean ignoreSslVerification() {
        return ignoreSslVerification;
    }

    public int readTimeoutMs() {
        return readTimeoutMs;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CsmsClientConfig that)) {
            return false;
        }
        return ignoreSslVerification == that.ignoreSslVerification
                && readTimeoutMs == that.readTimeoutMs
                && endpoint.equals(that.endpoint)
                && projectId.equals(that.projectId)
                && accessKey.equals(that.accessKey)
                && secretKey.equals(that.secretKey);
    }

    @Override
    public int hashCode() {
        int result = endpoint.hashCode();
        result = 31 * result + projectId.hashCode();
        result = 31 * result + accessKey.hashCode();
        result = 31 * result + secretKey.hashCode();
        result = 31 * result + (ignoreSslVerification ? 1 : 0);
        result = 31 * result + readTimeoutMs;
        return result;
    }

    @Override
    public String toString() {
        // Never log the secret key
        return "CsmsClientConfig{endpoint=" + endpoint
                + ", projectId=" + projectId
                + ", accessKey=" + accessKey
                + ", secretKey=***"
                + ", ignoreSslVerification=" + ignoreSslVerification
                + ", readTimeoutMs=" + readTimeoutMs
                + '}';
    }
}
