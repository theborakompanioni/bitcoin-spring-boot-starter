package org.tbk.spring.lnurl.security.session;

import lombok.extern.slf4j.Slf4j;
import org.springframework.util.Assert;
import org.tbk.lnurl.auth.K1;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Notifies the clients waiting for a wallet to sign their {@code k1} - on this application instance only.
 */
@Slf4j
public final class LnurlAuthSessionEventsBroker {

    /**
     * A client waiting for the {@code k1} of its session to be signed.
     */
    interface Subscriber {
        /**
         * Tells the client that its {@code k1} has been signed. Called at most once by the broker.
         */
        void sendAuthenticated();

        /**
         * Disconnects the client without an event, e.g. on shutdown.
         */
        void close();
    }

    // a page reconnecting while its previous stream has not timed out yet - more are not expected
    static final int MAX_SUBSCRIBERS_PER_K1 = 3;

    private final int maxSubscribers;

    // subscribers per k1 (hex)
    private final Map<String, Set<Subscriber>> subscribers = new ConcurrentHashMap<>();

    private final AtomicInteger subscriberCount = new AtomicInteger();

    private volatile boolean closed;

    public LnurlAuthSessionEventsBroker(int maxSubscribers) {
        Assert.isTrue(maxSubscribers > 0, "'maxSubscribers' must be positive");
        this.maxSubscribers = maxSubscribers;
    }

    /**
     * Notifies all subscribers waiting for the given {@code k1}.
     */
    public void notifyAuthenticated(K1 k1) {
        // atomic with 'subscribe': nobody can be added to a removed set
        Set<Subscriber> waiting = subscribers.remove(k1.toHex());
        if (waiting != null) {
            subscriberCount.addAndGet(-waiting.size());
            waiting.forEach(subscriber -> notify(subscriber, Subscriber::sendAuthenticated));
        }
    }

    // a failing subscriber must not prevent the others from being notified
    private static void notify(Subscriber subscriber, Consumer<Subscriber> action) {
        try {
            action.accept(subscriber);
        } catch (RuntimeException e) {
            log.warn("Error while notifying lnurl-auth session events subscriber: {}", e.getMessage(), e);
        }
    }

    /**
     * Disconnects all subscribers and rejects new ones, e.g. on shutdown - clients fall back to polling.
     */
    public void closeAll() {
        closed = true;
        subscribers.values().forEach(set -> set.forEach(subscriber -> notify(subscriber, Subscriber::close)));
    }

    int subscriberCount() {
        return subscriberCount.get();
    }

    /**
     * Registers a subscriber, unless a limit is reached or the broker is closed.
     *
     * @return true if the subscriber has been registered
     */
    boolean subscribe(K1 k1, Subscriber subscriber) {
        if (closed) {
            return false;
        }
        if (subscriberCount.incrementAndGet() > maxSubscribers) {
            subscriberCount.decrementAndGet();
            return false;
        }

        AtomicBoolean added = new AtomicBoolean();
        subscribers.compute(k1.toHex(), (key, set) -> {
            Set<Subscriber> result = set == null ? ConcurrentHashMap.newKeySet() : set;
            if (result.size() < MAX_SUBSCRIBERS_PER_K1) {
                added.set(result.add(subscriber));
            }
            return result.isEmpty() ? null : result;
        });

        if (!added.get()) {
            subscriberCount.decrementAndGet();
        }
        return added.get();
    }

    /**
     * Removes a subscriber - does nothing if it is not registered (anymore), e.g. because it has been notified.
     */
    void unsubscribe(K1 k1, Subscriber subscriber) {
        AtomicBoolean removed = new AtomicBoolean();
        subscribers.computeIfPresent(k1.toHex(), (key, set) -> {
            removed.set(set.remove(subscriber));
            return set.isEmpty() ? null : set;
        });
        if (removed.get()) {
            subscriberCount.decrementAndGet();
        }
    }
}
