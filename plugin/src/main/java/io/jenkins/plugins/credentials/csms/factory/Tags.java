package io.jenkins.plugins.credentials.csms.factory;

/**
 * The tags on the CSMS secret entry that we use (same schema as the AWS provider,
 * so existing tagging conventions carry over).
 */
public abstract class Tags {
    private static final String namespace = "jenkins:credentials:";

    public static final String type = namespace + "type";
    public static final String username = namespace + "username";
    public static final String filename = namespace + "filename";

    private Tags() {
    }
}
