package io.hcs.csms.core.model;

import java.util.List;

/**
 * A tag filter pair for the resource_instances/action API: a key and the acceptable
 * values (OR semantics within one pair, AND across pairs; HCS allows at most 10 pairs).
 */
public record CsmsTagPair(String key, List<String> values) {
}
