package org.tbk.lnurl.auth;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Ticker;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.RemovalListener;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;

import static java.util.Objects.requireNonNull;

@Slf4j
public final class InMemoryK1Cache implements K1Cache {
    private static final Duration DEFAULT_LIFETIME = Duration.ofMinutes(5);

    private static final RemovalListener<K1, K1> LOG_REMOVAL_LISTENER = notification -> {
        if (log.isDebugEnabled()) {
            log.debug("Remove k1 '{}' from in-memory k1 cache: {}", notification.getKey(), notification.getCause());
        }
    };

    private final Cache<K1, K1> cache;

    public InMemoryK1Cache() {
        this(DEFAULT_LIFETIME, Ticker.systemTicker());
    }

    @VisibleForTesting
    InMemoryK1Cache(Duration lifetime, Ticker ticker) {
        // expire after write (not access): a k1 must not stay valid indefinitely just because it is
        // being looked up repeatedly (e.g. by a client retrying authentication attempts).
        this.cache = CacheBuilder.newBuilder()
                .ticker(requireNonNull(ticker))
                .expireAfterWrite(requireNonNull(lifetime))
                .maximumSize(100_000)
                .removalListener(LOG_REMOVAL_LISTENER)
                .build();
    }

    @Override
    public void put(K1 k1) {
        cache.put(k1, k1);
    }

    @Override
    public boolean isPresent(K1 k1) {
        return cache.getIfPresent(k1) != null;
    }

    @Override
    public void remove(K1 k1) {
        cache.invalidate(k1);
    }
}
