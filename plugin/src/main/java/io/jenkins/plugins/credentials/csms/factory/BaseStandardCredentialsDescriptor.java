package io.jenkins.plugins.credentials.csms.factory;

import com.cloudbees.plugins.credentials.CredentialsDescriptor;

/**
 * Marker base: our synthetic credential types only exist under {@code CsmsCredentialsProvider},
 * never in Jenkins' built-in system store.
 */
public abstract class BaseStandardCredentialsDescriptor extends CredentialsDescriptor {
}
