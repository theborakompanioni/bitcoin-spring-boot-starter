package org.tbk.bitcoin.regtest.config;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.BitcoinNetwork;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.crypto.ECKey;
import org.bitcoinj.base.ScriptType;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import com.google.common.util.concurrent.AbstractScheduledService.Scheduler;
import org.tbk.bitcoin.regtest.mining.ScheduledRegtestMining;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.tbk.bitcoin.regtest.mining.CoinbaseRewardAddressSupplier;
import org.tbk.bitcoin.regtest.mining.RegtestMiner;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BitcoinRegtestMiningAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(MiningTestConfiguration.class, BitcoinRegtestMiningAutoConfiguration.class)
            .withPropertyValues(
                    "org.tbk.bitcoin.regtest.enabled=true",
                    "org.tbk.bitcoin.regtest.mining.enabled=true",
                    "org.tbk.bitcoin.regtest.mining.scheduled-mining-enabled=false",
                    "org.tbk.bitcoin.regtest.mining.mine-initial-amount-of-blocks=0"
            );

    @Test
    void itShouldUseConfiguredServerTimeout() throws Exception {
        this.contextRunner.withPropertyValues("org.tbk.bitcoin.regtest.mining.server-timeout=7s")
                .run(context -> {
                    BitcoinClient client = context.getBean(BitcoinClient.class);

                    List<Sha256Hash> blockHashes = context.getBean(RegtestMiner.class).mineBlocks(1);
                    assertThat(blockHashes, hasSize(1));

                    verify(client).waitForServer(7);
                });
    }

    @Test
    void itShouldUseDefaultServerTimeout() throws Exception {
        this.contextRunner.run(context -> {
            BitcoinClient client = context.getBean(BitcoinClient.class);

            context.getBean(RegtestMiner.class).mineBlocks(1);

            verify(client).waitForServer(30);
        });
    }

    @Test
    void itShouldStartScheduledMiningWithUserDefinedScheduler() {
        this.contextRunner.withPropertyValues("org.tbk.bitcoin.regtest.mining.scheduled-mining-enabled=true")
                .withBean("regtestMinerScheduler", Scheduler.class,
                        () -> Scheduler.newFixedDelaySchedule(Duration.ofHours(1), Duration.ofHours(1)))
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.getBeansOfType(ScheduledRegtestMining.class).values(), hasSize(1));
                });
    }

    @Test
    void itShouldBackOffIfRegtestIsNotEnabled() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        BitcoinRegtestAutoConfiguration.class,
                        BitcoinRegtestMiningAutoConfiguration.class
                ))
                .withPropertyValues("org.tbk.bitcoin.regtest.mining.enabled=true")
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.getBeansOfType(RegtestMiner.class).values(), is(empty()));
                });
    }

    @Test
    void itShouldRespectSubSecondSchedulerDurations() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        RegtestMiner miner = (count, addressSupplier) -> {
            calls.incrementAndGet();
            return List.of(Sha256Hash.ZERO_HASH);
        };

        BitcoinRegtestMiningAutoConfiguration.MinMaxDurationScheduler scheduler = BitcoinRegtestMiningAutoConfiguration.MinMaxDurationScheduler.builder()
                .minDuration(Duration.ofMillis(200))
                .maxDuration(Duration.ofMillis(300))
                .build();

        ScheduledRegtestMining sut = new ScheduledRegtestMining(miner, scheduler);
        sut.startAsync().awaitRunning(Duration.ofSeconds(10));
        try {
            Thread.sleep(1_000);
        } finally {
            sut.stopAsync().awaitTerminated(Duration.ofSeconds(10));
        }

        // a delay of 200-300ms (applied before every run) mines about 3-5 blocks within 1s - the upper bound is
        // generous to tolerate slow machines. truncating the delay to whole seconds (0s) would mine without any pause.
        assertThat(calls.get(), is(both(greaterThanOrEqualTo(2)).and(lessThanOrEqualTo(10))));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(BitcoinRegtestAutoConfigProperties.class)
    static class MiningTestConfiguration {

        @Bean
        BitcoinClient bitcoinClient() throws Exception {
            BitcoinClient client = mock(BitcoinClient.class);
            when(client.generateToAddress(anyInt(), any(Address.class))).thenReturn(List.of(Sha256Hash.ZERO_HASH));
            return client;
        }

        @Bean
        CoinbaseRewardAddressSupplier coinbaseRewardAddressSupplier() {
            Address address = new ECKey().toAddress(ScriptType.P2WPKH, BitcoinNetwork.REGTEST);
            return () -> address;
        }
    }
}
