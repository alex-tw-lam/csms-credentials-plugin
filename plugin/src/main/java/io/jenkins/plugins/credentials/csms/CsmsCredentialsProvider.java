package io.jenkins.plugins.credentials.csms;

import com.cloudbees.plugins.credentials.Credentials;
import com.cloudbees.plugins.credentials.CredentialsProvider;
import com.cloudbees.plugins.credentials.CredentialsStore;
import com.cloudbees.plugins.credentials.common.StandardCredentials;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.Extension;
import hudson.model.ItemGroup;
import hudson.model.ModelObject;
import hudson.security.ACL;
import io.hcs.csms.core.CsmsClientFactory;
import io.hcs.csms.core.CsmsSecretReader;
import io.hcs.csms.core.CsmsTagFilter;
import io.hcs.csms.core.cache.ExpiringMemoizingSupplier;
import io.hcs.csms.core.transform.NameTransformer;
import io.jenkins.plugins.credentials.csms.config.PluginConfiguration;
import io.jenkins.plugins.credentials.csms.factory.CsmsCredentialFactory;
import jenkins.model.Jenkins;
import org.acegisecurity.Authentication;

import javax.annotation.Nonnull;
import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Lists and resolves CSMS secrets as Jenkins credentials, in the shape of the AWS
 * Secrets Manager credentials provider:
 *
 * <ul>
 *   <li>Two-phase: LIST walks the metadata-only discovery API (never fetching values);
 *       RESOLVE reads the latest version at use time (never cached, never persisted).</li>
 *   <li>Listing failures log a warning and degrade to an empty list — a broken CSMS
 *       must not take Jenkins down.</li>
 *   <li>Serves jobs (system authentication) only.</li>
 * </ul>
 */
@Extension
public class CsmsCredentialsProvider extends CredentialsProvider {

    private static final Logger LOG = Logger.getLogger(CsmsCredentialsProvider.class.getName());

    private final CsmsClientFactory clientFactory = new CsmsClientFactory();

    private final Supplier<Collection<StandardCredentials>> supplier =
            ExpiringMemoizingSupplier.memoizeWithExpiration(this::listCredentials, this::cacheDuration);

    private volatile CsmsCredentialsStore store;

    @Override
    @NonNull
    public <C extends Credentials> List<C> getCredentials(@Nonnull Class<C> type,
                                                          ItemGroup itemGroup,
                                                          Authentication authentication) {
        if (ACL.SYSTEM.equals(authentication)) {
            Collection<StandardCredentials> credentials = Collections.emptyList();
            try {
                credentials = supplier.get();
            } catch (Exception e) {
                LOG.log(Level.WARNING, "Could not list credentials in CSMS: message=[{0}]", e.getMessage());
            }
            return credentials.stream()
                    .filter(credential -> type.isAssignableFrom(credential.getClass()))
                    .map(type::cast)
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    @Override
    public CredentialsStore getStore(ModelObject object) {
        if (object == Jenkins.get()) {
            if (store == null) {
                synchronized (this) {
                    if (store == null) {
                        store = new CsmsCredentialsStore(this);
                    }
                }
            }
            return store;
        }
        return null;
    }

    private Collection<StandardCredentials> listCredentials() {
        final PluginConfiguration config = PluginConfiguration.getInstance();
        final var client = clientFactory.get(config.toCsmsClientConfig());
        final var nameTransformer = config.toNameTransformer();

        // Discovery via the tag-filter API: the only single-call way to obtain
        // metadata + tags together on HCS
        final var summaries = new CsmsTagFilter(client).listAll();
        final var factory = new CsmsCredentialFactory(nameTransformer, new CsmsSecretReader(client));

        return summaries.stream()
                .map(factory::create)
                .flatMap(Optional::stream)
                .collect(Collectors.toList());
    }

    private Duration cacheDuration() {
        return PluginConfiguration.normalize(PluginConfiguration.getInstance().getCacheTtlSeconds());
    }
}
