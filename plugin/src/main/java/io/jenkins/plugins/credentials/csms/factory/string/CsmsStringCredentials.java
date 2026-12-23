package io.jenkins.plugins.credentials.csms.factory.string;

import com.cloudbees.plugins.credentials.CredentialsProvider;
import com.cloudbees.plugins.credentials.impl.BaseStandardCredentials;
import edu.umd.cs.findbugs.annotations.NonNull;
import hudson.Extension;
import hudson.util.Secret;
import io.jenkins.plugins.credentials.csms.CsmsCredentialsProvider;
import io.jenkins.plugins.credentials.csms.Messages;
import org.jenkinsci.plugins.plaincredentials.StringCredentials;

import javax.annotation.Nonnull;
import java.util.function.Supplier;

/**
 * A {@link StringCredentials} backed by a CSMS secret. The value is resolved from the
 * CSMS latest version at every use — it is never cached and never persisted in Jenkins.
 */
public class CsmsStringCredentials extends BaseStandardCredentials implements StringCredentials {

    private final Supplier<Secret> value;

    public CsmsStringCredentials(String id, String description, Supplier<Secret> value) {
        super(id, description);
        this.value = value;
    }

    @NonNull
    @Override
    public Secret getSecret() {
        return value.get();
    }

    @Extension
    @SuppressWarnings("unused")
    public static class DescriptorImpl extends BaseStandardCredentialsDescriptor {

        @Override
        @Nonnull
        public String getDisplayName() {
            return Messages.secretText();
        }

        @Override
        public String getIconClassName() {
            return "symbol-details";
        }

        @Override
        public boolean isApplicable(CredentialsProvider provider) {
            return provider instanceof CsmsCredentialsProvider;
        }
    }
}
