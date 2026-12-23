package io.jenkins.plugins.credentials.csms.factory;

/**
 * Corresponds to the Jenkinsfile credentials binding type names.
 */
public abstract class Type {
    public static final String string = "string";
    public static final String usernamePassword = "usernamePassword";

    private Type() {
    }
}
