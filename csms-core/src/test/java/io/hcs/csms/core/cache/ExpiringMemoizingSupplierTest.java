package io.hcs.csms.core.cache;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExpiringMemoizingSupplierTest {

    @Test
    void cachesWithinTtlAndRefreshesAfterExpiry() throws InterruptedException {
        final AtomicInteger calls = new AtomicInteger();
        final Supplier<String> supplier = ExpiringMemoizingSupplier.memoizeWithExpiration(
                () -> "v" + calls.incrementAndGet(), () -> Duration.ofMillis(50));

        assertEquals("v1", supplier.get());
        assertEquals("v1", supplier.get()); // served from cache
        Thread.sleep(80);
        assertEquals("v2", supplier.get()); // TTL elapsed, delegate ran again
        assertEquals(2, calls.get());
    }

    @Test
    void servesStaleValueWhenRefreshFails() throws InterruptedException {
        final AtomicInteger calls = new AtomicInteger();
        final Supplier<String> flaky = () -> {
            if (calls.incrementAndGet() == 1) {
                return "good";
            }
            throw new IllegalStateException("cloud is down");
        };
        final Supplier<String> supplier = ExpiringMemoizingSupplier.memoizeWithExpiration(
                flaky, () -> Duration.ofMillis(50));

        assertEquals("good", supplier.get());
        Thread.sleep(80);
        // Refresh fails; the previous value keeps being served instead of an exception
        assertEquals("good", supplier.get());
        assertEquals(2, calls.get());
    }

    @Test
    void firstLoadFailurePropagates() {
        final Supplier<String> failing = () -> {
            throw new IllegalStateException("unreachable");
        };
        final Supplier<String> supplier = ExpiringMemoizingSupplier.memoizeWithExpiration(
                failing, () -> Duration.ofSeconds(60));

        assertThrows(IllegalStateException.class, supplier::get);
    }

    // ------------------------------------------------- single-flight fan-out (await)

    /** A caller arriving while the first load is in flight joins it instead of starting another. */
    @Test
    void secondCallerSharesTheInFlightLoad() throws InterruptedException {
        final CountDownLatch loadStarted = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger calls = new AtomicInteger();
        final Supplier<String> supplier = ExpiringMemoizingSupplier.memoizeWithExpiration(
                () -> {
                    calls.incrementAndGet();
                    loadStarted.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        throw new AssertionError("interrupted", e);
                    }
                    return "v1";
                },
                () -> Duration.ofSeconds(60));

        final Thread refresher = new Thread(supplier::get);
        refresher.start();
        assertTrue(loadStarted.await(5, TimeUnit.SECONDS)); // refresher is inside the delegate

        final Thread waiter = new Thread(supplier::get);
        waiter.start();
        awaitParked(waiter); // waiter joined the in-flight load (the await path)

        release.countDown();
        refresher.join(5000);
        waiter.join(5000);

        assertEquals(1, calls.get()); // exactly one load; the waiter joined it
    }

    /** A caller waiting on an in-flight load that fails receives the same failure. */
    @Test
    void waiterReceivesTheInFlightFailure() throws InterruptedException {
        final CountDownLatch loadStarted = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger calls = new AtomicInteger();
        final Supplier<String> supplier = ExpiringMemoizingSupplier.memoizeWithExpiration(
                () -> {
                    calls.incrementAndGet();
                    loadStarted.countDown();
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        throw new AssertionError("interrupted", e);
                    }
                    throw new IllegalStateException("cloud is down");
                },
                () -> Duration.ofSeconds(60));

        final AtomicReference<Throwable> refresherFailure = new AtomicReference<>();
        final Thread refresher = new Thread(() -> {
            try {
                supplier.get();
            } catch (Throwable t) {
                refresherFailure.set(t);
            }
        });
        refresher.start();
        assertTrue(loadStarted.await(5, TimeUnit.SECONDS));

        final AtomicReference<Throwable> waiterFailure = new AtomicReference<>();
        final Thread waiter = new Thread(() -> {
            try {
                supplier.get();
            } catch (Throwable t) {
                waiterFailure.set(t);
            }
        });
        waiter.start();
        awaitParked(waiter);

        release.countDown();
        refresher.join(5000);
        waiter.join(5000);

        assertInstanceOf(IllegalStateException.class, refresherFailure.get());
        assertInstanceOf(IllegalStateException.class, waiterFailure.get()); // unwrapped from CompletionException
        assertEquals(1, calls.get());
    }

    /** Parked in {@code CompletableFuture.join()} inside await — WAITING, not NEW/RUNNABLE. */
    private static void awaitParked(Thread waiter) throws InterruptedException {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (waiter.getState() != Thread.State.WAITING) {
            assertTrue(System.nanoTime() < deadline, "waiter never parked in await");
            Thread.sleep(10);
        }
    }
}
