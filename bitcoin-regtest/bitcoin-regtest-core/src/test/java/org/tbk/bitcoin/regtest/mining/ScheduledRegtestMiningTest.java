package org.tbk.bitcoin.regtest.mining;

import com.google.common.util.concurrent.AbstractScheduledService.Scheduler;
import org.bitcoinj.base.Sha256Hash;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class ScheduledRegtestMiningTest {

    @Test
    void itShouldContinueMiningAfterError() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch successfulCalls = new CountDownLatch(3);

        RegtestMiner miner = (count, addressSupplier) -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("No wallet is loaded");
            }
            successfulCalls.countDown();
            return List.of(Sha256Hash.ZERO_HASH);
        };

        ScheduledRegtestMining sut = new ScheduledRegtestMining(miner,
                Scheduler.newFixedDelaySchedule(Duration.ZERO, Duration.ofMillis(10)));

        sut.startAsync().awaitRunning(Duration.ofSeconds(10));
        try {
            assertThat(successfulCalls.await(10, TimeUnit.SECONDS), is(true));
            assertThat(sut.isRunning(), is(true));
        } finally {
            sut.stopAsync().awaitTerminated(Duration.ofSeconds(10));
        }
    }
}
