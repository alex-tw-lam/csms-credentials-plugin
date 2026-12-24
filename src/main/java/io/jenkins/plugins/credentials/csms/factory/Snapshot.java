package io.jenkins.plugins.credentials.csms.factory;

import java.io.Serializable;
import java.util.function.Supplier;

/**
 * An in-memory, already-resolved value supplier — used by the snapshot takers when a
 * credential must be serialized to an agent.
 */
public class Snapshot<T> implements Supplier<T>, Serializable {

    private static final long serialVersionUID = 1L;

    private final T value;

    public Snapshot(T value) {
        this.value = value;
    }

    @Override
    public T get() {
        return value;
    }
}
