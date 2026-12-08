package org.tbk.lnurl.auth;

import com.google.common.base.Ticker;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class InMemoryK1CacheTest {

    private static final Duration LIFETIME = Duration.ofMinutes(5);

    private final FakeTicker ticker = new FakeTicker();

    private final InMemoryK1Cache sut = new InMemoryK1Cache(LIFETIME, ticker);

    private final K1 k1 = new SimpleK1Factory().create();

    @Test
    void itShouldContainK1WithinLifetime() {
        sut.put(k1);
        ticker.advance(LIFETIME.minusSeconds(1));

        assertThat(sut.isPresent(k1), is(true));
    }

    @Test
    void itShouldExpireK1AfterLifetimeEvenIfAccessedRepeatedly() {
        sut.put(k1);

        for (int i = 0; i < 10; i++) {
            ticker.advance(Duration.ofMinutes(1));
            sut.isPresent(k1);
        }

        assertThat(sut.isPresent(k1), is(false));
    }

    @Test
    void itShouldRemoveK1() {
        sut.put(k1);
        sut.remove(k1);

        assertThat(sut.isPresent(k1), is(false));
    }

    @Test
    void itShouldReserveK1Once() {
        sut.put(k1);

        assertThat(sut.reserve(k1), is(true));
        assertThat(sut.reserve(k1), is(false));
        assertThat("reserved k1 stays present", sut.isPresent(k1), is(true));
    }

    @Test
    void itShouldReserveK1AgainAfterRelease() {
        sut.put(k1);
        assertThat(sut.reserve(k1), is(true));

        sut.release(k1);

        assertThat(sut.reserve(k1), is(true));
    }

    @Test
    void itShouldNotReserveUnknownK1() {
        assertThat(sut.reserve(k1), is(false));
        assertThat(sut.isPresent(k1), is(false));

        // a failed reservation must not block a later one
        sut.put(k1);
        assertThat(sut.reserve(k1), is(true));
    }

    @Test
    void itShouldNotReserveExpiredK1() {
        sut.put(k1);
        ticker.advance(LIFETIME);

        assertThat(sut.reserve(k1), is(false));
    }

    @Test
    void itShouldNotReserveRemovedK1() {
        sut.put(k1);
        assertThat(sut.reserve(k1), is(true));

        sut.remove(k1);

        assertThat(sut.reserve(k1), is(false));
    }

    @Test
    void itShouldNotExtendLifetimeOfReservedK1() {
        sut.put(k1);

        for (int i = 0; i < 10; i++) {
            ticker.advance(Duration.ofMinutes(1));
            if (sut.reserve(k1)) {
                sut.release(k1);
            }
        }

        assertThat(sut.isPresent(k1), is(false));
        assertThat(sut.reserve(k1), is(false));
    }

    @Test
    void itShouldReserveK1OnlyOnceConcurrently() throws Exception {
        int threads = 16;
        for (int round = 0; round < 100; round++) {
            K1 value = new SimpleK1Factory().create();
            sut.put(value);

            CountDownLatch start = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(threads);
            try {
                List<Future<Boolean>> results = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                    results.add(executor.submit(() -> {
                        start.await();
                        return sut.reserve(value);
                    }));
                }
                start.countDown();

                int successful = 0;
                for (Future<Boolean> result : results) {
                    if (result.get(10, TimeUnit.SECONDS)) {
                        successful++;
                    }
                }
                assertThat(successful, is(1));
            } finally {
                executor.shutdownNow();
            }
        }
    }

    @Test
    void itShouldNotReserveK1RemovedByReservationHolderConcurrently() throws Exception {
        // the holder of a reservation uses the k1 (removes it) while others try to reserve it
        int threads = 8;
        for (int round = 0; round < 100; round++) {
            K1 value = new SimpleK1Factory().create();
            sut.put(value);
            assertThat(sut.reserve(value), is(true));

            CountDownLatch start = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(threads);
            try {
                List<Future<Boolean>> results = new ArrayList<>();
                for (int i = 0; i < threads; i++) {
                    results.add(executor.submit(() -> {
                        start.await();
                        boolean reserved = false;
                        for (int attempt = 0; attempt < 1_000; attempt++) {
                            reserved |= sut.reserve(value);
                        }
                        return reserved;
                    }));
                }
                start.countDown();
                sut.remove(value);

                for (Future<Boolean> result : results) {
                    assertThat("a used k1 must never be reserved again", result.get(10, TimeUnit.SECONDS), is(false));
                }
            } finally {
                executor.shutdownNow();
            }
        }
    }

    private static final class FakeTicker extends Ticker {
        private final AtomicLong nanos = new AtomicLong();

        @Override
        public long read() {
            return nanos.get();
        }

        void advance(Duration duration) {
            nanos.addAndGet(duration.toNanos());
        }
    }
}
