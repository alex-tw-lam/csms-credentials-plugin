package io.hcs.csms.core;

import com.huaweicloud.sdk.core.auth.BasicCredentials;
import com.huaweicloud.sdk.core.auth.ICredential;
import com.huaweicloud.sdk.core.http.HttpConfig;
import com.huaweicloud.sdk.csms.v1.CsmsClient;

/**
 * Holds at most one live SDK client, rebuilt only when the {@link CsmsClientConfig} changes
 * (mirrors the ClientCache pattern of the AWS Secrets Manager credentials provider).
 *
 * <p>Instance-based (not static) so tests and multiple Jenkins contexts stay independent.</p>
 */
public final class CsmsClientFactory {

    private CsmsClientConfig config;
    private CsmsClient client;

    /**
     * Returns the cached client for this config, building a new one if (and only if)
     * the config differs from the one the current client was built with.
     */
    public synchronized CsmsClient get(CsmsClientConfig config) {
        if (client == null || !config.equals(this.config)) {
            this.config = config;
            this.client = build(config);
        }
        return client;
    }

    private static CsmsClient build(CsmsClientConfig config) {
        final HttpConfig httpConfig = new HttpConfig()
                .withTimeout(config.readTimeoutMs())
                .withConnectionTimeout(config.readTimeoutMs())
                .withReadTimeout(config.readTimeoutMs());
        if (config.ignoreSslVerification()) {
            httpConfig.withIgnoreSSLVerification(true);
        }

        final ICredential credentials = new BasicCredentials()
                .withAk(config.accessKey())
                .withSk(config.secretKey())
                .withProjectId(config.projectId());

        return CsmsClient.newBuilder()
                .withHttpConfig(httpConfig)
                .withCredential(credentials)
                .withEndpoint(config.endpoint())
                .build();
    }
}
