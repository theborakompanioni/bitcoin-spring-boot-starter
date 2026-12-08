package org.tbk.lnurl.auth;

import com.google.common.base.Ticker;
import org.junit.jupiter.api.Test;

import java.time.Duration;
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
