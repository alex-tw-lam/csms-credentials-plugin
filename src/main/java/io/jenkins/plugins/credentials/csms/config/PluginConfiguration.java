package io.jenkins.plugins.credentials.csms.config;

import hudson.Extension;
import hudson.util.Secret;
import io.hcs.csms.core.CsmsClientConfig;
import io.hcs.csms.core.transform.NameTransformer;
import java.time.Duration;
import java.util.logging.Logger;
import jenkins.model.GlobalConfiguration;
import net.sf.json.JSONObject;
import org.jenkinsci.Symbol;
import org.kohsuke.stapler.DataBoundSetter;
import org.kohsuke.stapler.StaplerRequest2;

/**
 * Global plugin configuration: CSMS endpoint, project, AK/SK, list-cache TTL.
 * CasC-ready via {@code @Symbol("csmsCredentialsProvider")}.
 */
@Extension
@Symbol("csmsCredentialsProvider")
public final class PluginConfiguration extends GlobalConfiguration {

    private static final Logger LOG = Logger.getLogger(PluginConfiguration.class.getName());

    /** The cache is never truly turned off, just made very short, as it needs a non-zero duration. */
    private static final Duration NO_CACHE = Duration.ofNanos(1);

    private static final Duration DEFAULT_CACHE = Duration.ofSeconds(300);

    private String endpoint;
    private String projectId;
    private String accessKey;
    private Secret secretKey;
    private Integer cacheTtlSeconds;
    private Boolean ignoreSslVerification;
    private String removePrefix;

    public PluginConfiguration() {
        load();
    }

    public static PluginConfiguration getInstance() {
        return all().get(PluginConfiguration.class);
    }

    /** List-cache duration from the (lazily re-read) TTL setting. */
    public static Duration normalize(Integer cacheTtlSeconds) {
        if (cacheTtlSeconds == null) {
            return DEFAULT_CACHE;
        }
        if (cacheTtlSeconds <= 0) {
            return NO_CACHE;
        }
        return Duration.ofSeconds(cacheTtlSeconds);
    }

    // ------------------------------------------------------------------ accessors

    public String getEndpoint() {
        return endpoint;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
        save();
    }

    public String getProjectId() {
        return projectId;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setProjectId(String projectId) {
        this.projectId = projectId;
        save();
    }

    public String getAccessKey() {
        return accessKey;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
        save();
    }

    public Secret getSecretKey() {
        return secretKey;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey == null || secretKey.isBlank() ? null : Secret.fromString(secretKey);
        save();
    }

    public Integer getCacheTtlSeconds() {
        return cacheTtlSeconds;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setCacheTtlSeconds(Integer cacheTtlSeconds) {
        this.cacheTtlSeconds = cacheTtlSeconds;
        save();
    }

    public Boolean getIgnoreSslVerification() {
        return ignoreSslVerification;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setIgnoreSslVerification(Boolean ignoreSslVerification) {
        this.ignoreSslVerification = ignoreSslVerification;
        save();
    }

    /** Optional literal prefix stripped from secret names to derive credential IDs. */
    public String getRemovePrefix() {
        return removePrefix;
    }

    @DataBoundSetter
    @SuppressWarnings("unused")
    public void setRemovePrefix(String removePrefix) {
        this.removePrefix = removePrefix;
        save();
    }

    // ------------------------------------------------------------------ bridge into csms-core

    /**
     * Core client config. Throws if unconfigured, which the provider turns into a
     * logged warning plus an empty credential list.
     */
    public CsmsClientConfig toCsmsClientConfig() {
        final String sk = secretKey != null ? secretKey.getPlainText() : "";
        return new CsmsClientConfig(
                requireConfigured(endpoint, "CSMS endpoint"),
                requireConfigured(projectId, "project id"),
                requireConfigured(accessKey, "access key"),
                requireConfigured(sk, "secret key"),
                Boolean.TRUE.equals(ignoreSslVerification),
                30000);
    }

    public NameTransformer toNameTransformer() {
        if (removePrefix == null || removePrefix.isBlank()) {
            return NameTransformer.identity();
        }
        return NameTransformer.removePrefix(removePrefix.trim());
    }

    private static String requireConfigured(String value, String what) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("CSMS Credentials plugin is missing its " + what
                    + " — configure it under Manage Jenkins → Configure System");
        }
        return value.trim();
    }

    @Override
    public synchronized boolean configure(StaplerRequest2 req, JSONObject json) {
        // Workaround for optional flat fields: clear before binding so unchecked
        // checkboxes / emptied textboxes reset to null rather than lingering.
        this.cacheTtlSeconds = null;
        this.ignoreSslVerification = null;
        this.removePrefix = null;

        req.bindJSON(this, json);
        save();
        return true;
    }
}
