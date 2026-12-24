package io.hcs.csms.core;

/**
 * The secret version exists but carries neither a secret_string nor a secret_binary.
 */
public final class CsmsEmptySecretException extends CsmsAccessException {

    public CsmsEmptySecretException(String secretName) {
        super("CSMS secret '" + secretName + "' contained neither a secret_string nor a secret_binary value");
    }
}
