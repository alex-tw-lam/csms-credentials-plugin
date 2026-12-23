package io.hcs.csms.core;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.hcs.csms.core.cache.ExpiringMemoizingSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.time.Duration;

/**
 * Starts a fresh WireMock fake CSMS per test and points the real Huawei SDK at it.
 * No Jenkins, no HCS — this is the local test harness.
 */
abstract class WireMockCsms {

    protected static final String PROJECT = "test-project";

    protected WireMockServer wm;
    protected CsmsClientConfig config;
    protected CsmsClientFactory factory;

    @BeforeEach
    void startWireMock() {
        wm = new WireMockServer(new WireMockConfiguration().dynamicPort());
        wm.start();
        // Point the static DSL (stubFor/verify) at THIS server instead of the 8080 default
        com.github.tomakehurst.wiremock.client.WireMock.configureFor("localhost", wm.port());
        config = new CsmsClientConfig("http://localhost:" + wm.port(), PROJECT,
                "AKTEST", "SKTEST", false, 30000);
        factory = new CsmsClientFactory();
    }

    @AfterEach
    void stopWireMock() {
        wm.stop();
    }

    /** Memoized supplier with a controllable TTL, for provider-style tests. */
    protected static <T> java.util.function.Supplier<T> memoizedFor(
            java.util.function.Supplier<T> delegate, Duration ttl) {
        return ExpiringMemoizingSupplier.memoizeWithExpiration(delegate, () -> ttl);
    }
}
