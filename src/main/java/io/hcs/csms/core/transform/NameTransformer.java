package io.hcs.csms.core.transform;

import java.util.Comparator;
import java.util.List;

/**
 * Derives the Jenkins credential ID from the CSMS secret name
 * (mirrors the AWS provider's name transformations).
 */
public interface NameTransformer {

    String apply(String secretName);

    /** Pass-through. */
    static NameTransformer identity() {
        return name -> name;
    }

    /** Removes a single literal prefix, if present. */
    static NameTransformer removePrefix(String prefix) {
        return name -> name.startsWith(prefix) ? name.substring(prefix.length()) : name;
    }

    /**
     * Removes the longest matching prefix from the set (most specific wins).
     * A transformation that maps two secrets to the same ID is a configuration error;
     * HCS secret names are unique, so removing distinct prefixes keeps them unique.
     */
    static NameTransformer removePrefixes(List<String> prefixes) {
        final List<String> sorted = prefixes.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
        return name -> {
            for (String prefix : sorted) {
                if (name.startsWith(prefix)) {
                    return name.substring(prefix.length());
                }
            }
            return name;
        };
    }
}
