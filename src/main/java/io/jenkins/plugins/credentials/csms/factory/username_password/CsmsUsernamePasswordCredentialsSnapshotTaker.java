package io.jenkins.plugins.credentials.csms.factory.username_password;

import com.cloudbees.plugins.credentials.CredentialsSnapshotTaker;
import hudson.Extension;
import hudson.util.Secret;
import io.jenkins.plugins.credentials.csms.factory.Snapshot;

@Extension
@SuppressWarnings("unused")
public class CsmsUsernamePasswordCredentialsSnapshotTaker
        extends CredentialsSnapshotTaker<CsmsUsernamePasswordCredentials> {

    @Override
    public Class<CsmsUsernamePasswordCredentials> type() {
        return CsmsUsernamePasswordCredentials.class;
    }

    @Override
    public CsmsUsernamePasswordCredentials snapshot(CsmsUsernamePasswordCredentials credential) {
        return new CsmsUsernamePasswordCredentials(
                credential.getId(),
                credential.getDescription(),
                new SecretSnapshot(credential.getPassword()),
                credential.getUsername());
    }

    private static class SecretSnapshot extends Snapshot<Secret> {
        SecretSnapshot(Secret value) {
            super(value);
        }
    }
}
