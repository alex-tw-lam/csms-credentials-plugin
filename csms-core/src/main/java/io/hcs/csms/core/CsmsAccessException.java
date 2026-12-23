package io.hcs.csms.core;

/**
 * A CSMS API call failed (transport or HTTP error), or the payload was unusable.
 */
public class CsmsAccessException extends RuntimeException {

    public CsmsAccessException(String message) {
        super(message);
    }

    public CsmsAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
