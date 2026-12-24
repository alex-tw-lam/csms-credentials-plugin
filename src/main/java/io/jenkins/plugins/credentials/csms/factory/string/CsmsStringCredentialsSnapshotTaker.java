package io.jenkins.plugins.credentials.csms.factory.string;

import com.cloudbees.plugins.credentials.CredentialsSnapshotTaker;
import hudson.Extension;
import hudson.util.Secret;
import io.jenkins.plugins.credentials.csms.factory.Snapshot;

@Extension
@SuppressWarnings("unused")
public class CsmsStringCredentialsSnapshotTaker extends CredentialsSnapshotTaker<CsmsStringCredentials> {

    @Override
    public Class<CsmsStringCredentials> type() {
        return CsmsStringCredentials.class;
    }

    @Override
    public CsmsStringCredentials snapshot(CsmsStringCredentials credential) {
        return new CsmsStringCredentials(
                credential.getId(), credential.getDescription(), new SecretSnapshot(credential.getSecret()));
    }

    private static class SecretSnapshot extends Snapshot<Secret> {
        SecretSnapshot(Secret value) {
            super(value);
        }
    }
}
