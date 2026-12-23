package io.jenkins.plugins.credentials.csms.factory;

import com.cloudbees.plugins.credentials.common.StandardCredentials;
import hudson.util.Secret;
import io.hcs.csms.core.CsmsAccessException;
import io.hcs.csms.core.CsmsSecretReader;
import io.hcs.csms.core.model.CsmsSecretSummary;
import io.hcs.csms.core.model.CsmsSecretValue;
import io.hcs.csms.core.transform.NameTransformer;
import io.jenkins.plugins.credentials.csms.factory.string.CsmsStringCredentials;
import io.jenkins.plugins.credentials.csms.factory.username_password.CsmsUsernamePasswordCredentials;

import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Turns one CSMS secret (with tags) into one Jenkins credential, or nothing.
 *
 * <ul>
 *   <li>Credential ID = secret name (after the name transformation).</li>
 *   <li>Type = {@code jenkins:credentials:type} tag; unknown or missing tag = secret is ignored.</li>
 *   <li>Values are resolved from the latest CSMS version lazily, at use time.</li>
 * </ul>
 */
public final class CsmsCredentialFactory {

    private static final Logger LOG = Logger.getLogger(CsmsCredentialFactory.class.getName());

    private final NameTransformer nameTransformer;
    private final CsmsSecretReader reader;

    public CsmsCredentialFactory(NameTransformer nameTransformer, CsmsSecretReader reader) {
        this.nameTransformer = nameTransformer;
        this.reader = reader;
    }

    public Optional<StandardCredentials> create(CsmsSecretSummary summary) {
        // Only ENABLED secrets can be read back; DISABLED/PENDING_DELETE/FROZEN are skipped
        if (summary.state() != null && !"ENABLED".equals(summary.state())) {
            return Optional.empty();
        }

        final String type = summary.tag(Tags.type);
        if (type == null) {
            return Optional.empty();
        }

        final String id = nameTransformer.apply(summary.name());
        final String description = summary.description();

        return switch (type) {
            case Type.string -> Optional.of(new CsmsStringCredentials(id, description, valueSupplier(summary)));
            case Type.usernamePassword -> {
                final String username = summary.tag(Tags.username);
                if (username == null) {
                    LOG.warning(() -> "CSMS secret '" + summary.name()
                            + "' is tagged " + Tags.username + "=missing; skipping");
                    yield Optional.empty();
                }
                yield Optional.of(new CsmsUsernamePasswordCredentials(id, description,
                        valueSupplier(summary), username));
            }
            default -> Optional.empty();
        };
    }

    private Supplier<Secret> valueSupplier(CsmsSecretSummary summary) {
        final String secretName = summary.name();
        final String id = nameTransformer.apply(summary.name());
        return () -> {
            try {
                final CsmsSecretValue value = reader.readLatest(secretName);
                if (value.secretString() == null) {
                    // Binary-only secrets are not exposed as Jenkins credentials in v0.1
                    throw new CsmsAccessException("CSMS secret '" + secretName
                            + "' has no secret_string (secret_binary credentials are not supported yet)");
                }
                return Secret.fromString(value.secretString());
            } catch (CsmsAccessException e) {
                // Standard Jenkins mechanism: the credential appears "unavailable" rather
                // than crashing the build
                throw new com.cloudbees.plugins.credentials.CredentialsUnavailableException(
                        id, e.getMessage(), e);
            }
        };
    }
}
