package org.tbk.spring.lnurl.security.session;

import org.junit.jupiter.api.Test;
import org.tbk.lnurl.auth.K1;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.tbk.spring.lnurl.security.test.shared.TestWallets.randomK1;

class LnurlAuthSessionEventsBrokerTest {

    /**
     * Records calls and unsubscribes itself when closed - like an event stream does.
     */
    private static class TestSubscriber implements LnurlAuthSessionEventsBroker.Subscriber {
        private final LnurlAuthSessionEventsBroker broker;
        private final K1 k1;
        private final AtomicInteger authenticated = new AtomicInteger();
        private final AtomicInteger closed = new AtomicInteger();

        TestSubscriber(LnurlAuthSessionEventsBroker broker, K1 k1) {
            this.broker = broker;
            this.k1 = k1;
        }

        boolean subscribe() {
            return broker.subscribe(k1, this);
        }

        @Override
        public void sendAuthenticated() {
            authenticated.incrementAndGet();
        }

        @Override
        public void close() {
            closed.incrementAndGet();
            broker.unsubscribe(k1, this);
        }
    }

    private final LnurlAuthSessionEventsBroker sut = new LnurlAuthSessionEventsBroker(5);

    @Test
    void itShouldRejectInvalidLimit() {
        assertThrows(IllegalArgumentException.class, () -> new LnurlAuthSessionEventsBroker(0));
    }

    @Test
    void itShouldNotifySubscribersOfK1Once() {
        K1 k1 = randomK1();
        TestSubscriber subscriber1 = new TestSubscriber(sut, k1);
        TestSubscriber subscriber2 = new TestSubscriber(sut, k1);
        TestSubscriber other = new TestSubscriber(sut, randomK1());
        subscriber1.subscribe();
        subscriber2.subscribe();
        other.subscribe();
        assertThat(sut.subscriberCount(), is(3));

        sut.notifyAuthenticated(k1);
        sut.notifyAuthenticated(k1);

        assertThat(subscriber1.authenticated.get(), is(1));
        assertThat(subscriber2.authenticated.get(), is(1));
        assertThat(other.authenticated.get(), is(0));
        assertThat(sut.subscriberCount(), is(1));
    }

    @Test
    void itShouldNotCountNotifiedSubscribersTwiceWhenTheyUnsubscribe() {
        K1 k1 = randomK1();
        TestSubscriber subscriber = new TestSubscriber(sut, k1);
        subscriber.subscribe();

        sut.notifyAuthenticated(k1);
        sut.unsubscribe(k1, subscriber);
        sut.unsubscribe(k1, subscriber);

        assertThat(sut.subscriberCount(), is(0));
    }

    @Test
    void itShouldLimitSubscribersPerK1() {
        K1 k1 = randomK1();
        for (int i = 0; i < LnurlAuthSessionEventsBroker.MAX_SUBSCRIBERS_PER_K1; i++) {
            assertThat(new TestSubscriber(sut, k1).subscribe(), is(true));
        }

        assertThat(new TestSubscriber(sut, k1).subscribe(), is(false));
        assertThat(sut.subscriberCount(), is(LnurlAuthSessionEventsBroker.MAX_SUBSCRIBERS_PER_K1));
        assertThat("other k1s are not affected", new TestSubscriber(sut, randomK1()).subscribe(), is(true));
    }

    @Test
    void itShouldLimitSubscribersInTotal() {
        List<TestSubscriber> subscribers = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            TestSubscriber subscriber = new TestSubscriber(sut, randomK1());
            assertThat(subscriber.subscribe(), is(true));
            subscribers.add(subscriber);
        }

        assertThat(new TestSubscriber(sut, randomK1()).subscribe(), is(false));
        assertThat(sut.subscriberCount(), is(5));

        subscribers.getFirst().close();
        assertThat(new TestSubscriber(sut, randomK1()).subscribe(), is(true));
    }

    @Test
    void itShouldCloseAllSubscribers() {
        TestSubscriber subscriber1 = new TestSubscriber(sut, randomK1());
        TestSubscriber subscriber2 = new TestSubscriber(sut, randomK1());
        subscriber1.subscribe();
        subscriber2.subscribe();

        sut.closeAll();

        assertThat(subscriber1.closed.get(), is(1));
        assertThat(subscriber2.closed.get(), is(1));
        assertThat(subscriber1.authenticated.get(), is(0));
        assertThat(sut.subscriberCount(), is(0));
    }

    /**
     * Subscribing concurrently with notifying: every subscriber is either notified or still subscribed,
     * and the count of subscribers stays consistent.
     */
    @Test
    void itShouldStayConsistentWhenSubscribingAndNotifyingConcurrently() throws Exception {
        LnurlAuthSessionEventsBroker broker = new LnurlAuthSessionEventsBroker(100_000);
        int rounds = 2_000;

        try (ExecutorService executor = Executors.newFixedThreadPool(4)) {
            for (int round = 0; round < rounds; round++) {
                K1 k1 = randomK1();
                TestSubscriber subscriber1 = new TestSubscriber(broker, k1);
                TestSubscriber subscriber2 = new TestSubscriber(broker, k1);
                CountDownLatch start = new CountDownLatch(1);

                Future<Boolean> subscribed1 = executor.submit(() -> {
                    start.await();
                    return subscriber1.subscribe();
                });
                Future<Boolean> subscribed2 = executor.submit(() -> {
                    start.await();
                    return subscriber2.subscribe();
                });
                Future<?> notified = executor.submit(() -> {
                    start.await();
                    broker.notifyAuthenticated(k1);
                    return null;
                });
                start.countDown();
                assertThat(subscribed1.get(5, TimeUnit.SECONDS), is(true));
                assertThat(subscribed2.get(5, TimeUnit.SECONDS), is(true));
                notified.get(5, TimeUnit.SECONDS);

                // subscribers that missed the notification are still subscribed and get the next one
                broker.notifyAuthenticated(k1);
                assertThat(subscriber1.authenticated.get(), is(1));
                assertThat(subscriber2.authenticated.get(), is(1));
            }
        }

        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldRejectSubscribersAfterClose() {
        sut.closeAll();

        assertThat(new TestSubscriber(sut, randomK1()).subscribe(), is(false));
        assertThat(sut.subscriberCount(), is(0));
    }

    @Test
    void itShouldNotifyAllSubscribersEvenIfOneFails() {
        K1 k1 = randomK1();
        TestSubscriber failing = new TestSubscriber(sut, k1) {
            @Override
            public void sendAuthenticated() {
                super.sendAuthenticated();
                throw new IllegalStateException("test");
            }
        };
        TestSubscriber subscriber = new TestSubscriber(sut, k1);
        failing.subscribe();
        subscriber.subscribe();

        sut.notifyAuthenticated(k1);

        assertThat(failing.authenticated.get(), is(1));
        assertThat(subscriber.authenticated.get(), is(1));
    }
}
