package io.jenkins.plugins.credentials.csms;

import com.cloudbees.plugins.credentials.Credentials;
import com.cloudbees.plugins.credentials.CredentialsProvider;
import com.cloudbees.plugins.credentials.CredentialsStore;
import com.cloudbees.plugins.credentials.CredentialsStoreAction;
import com.cloudbees.plugins.credentials.domains.Domain;
import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.Nullable;
import hudson.model.ItemGroup;
import hudson.model.ModelObject;
import hudson.security.ACL;
import jenkins.model.Jenkins;

import javax.annotation.Nonnull;
import java.util.Collections;
import java.util.List;

/**
 * Read-only view of the CSMS secrets. Secrets are authored in the HCS console/CLI/Terraform —
 * never through Jenkins.
 */
public class CsmsCredentialsStore extends CredentialsStore {

    private final CsmsCredentialsProvider provider;

    public CsmsCredentialsStore(CsmsCredentialsProvider provider) {
        super(CsmsCredentialsProvider.class);
        this.provider = provider;
    }

    @Nonnull
    @Override
    public ModelObject getContext() {
        return Jenkins.get();
    }

    @Override
    public boolean hasPermission(@NonNull org.acegisecurity.Authentication authentication,
                                 @NonNull hudson.security.Permission permission) {
        return CredentialsProvider.VIEW.equals(permission)
                && Jenkins.get().getACL().hasPermission(authentication, permission);
    }

    @Nonnull
    @Override
    public List<Credentials> getCredentials(@NonNull Domain domain) {
        // Only the global domain is supported
        if (Domain.global().equals(domain) && Jenkins.get().hasPermission(CredentialsProvider.VIEW)) {
            return provider.getCredentials(Credentials.class, (ItemGroup<?>) Jenkins.get(), ACL.SYSTEM);
        }
        return Collections.emptyList();
    }

    @Override
    public boolean addCredentials(@Nonnull Domain domain, @Nonnull Credentials credentials) {
        throw new UnsupportedOperationException(
                "Jenkins may not add credentials to Huawei Cloud Stack CSMS");
    }

    @Override
    public boolean removeCredentials(@NonNull Domain domain, @NonNull Credentials credentials) {
        throw new UnsupportedOperationException(
                "Jenkins may not remove credentials from Huawei Cloud Stack CSMS");
    }

    @Override
    public boolean updateCredentials(@Nonnull Domain domain, @Nonnull Credentials current,
                                     @Nonnull Credentials replacement) {
        throw new UnsupportedOperationException(
                "Jenkins may not update credentials in Huawei Cloud Stack CSMS");
    }

    @Nullable
    @Override
    public CredentialsStoreAction getStoreAction() {
        // v0.1: no dedicated store action — the provider still serves dropdowns,
        // withCredentials bindings and CasC.
        return null;
    }
}
