package org.tbk.bitcoin.jsonrpc.config;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.bitcoinj.base.BitcoinNetwork;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.consensusj.bitcoin.jsonrpc.RpcConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthContributor;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.tbk.bitcoin.jsonrpc.cache.CacheFacade;

import java.net.URI;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

class BitcoinJsonRpcAutoConfigurationConditionsTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    BitcoinJsonRpcClientAutoConfiguration.class,
                    BitcoinJsonRpcCacheAutoConfiguration.class,
                    BitcoinJsonRpcMetricsConfiguration.class,
                    BitcoinJsonRpcHealthContributorAutoConfiguration.class
            ));

    private static BitcoinClient unreachableClient() {
        // port 1 is never reachable - creating the client does not open a connection
        return new BitcoinClient(new RpcConfig(BitcoinNetwork.REGTEST, URI.create("http://localhost:1"), "test", "test"));
    }

    @Configuration(proxyBeanMethods = false)
    static class SingleClientConfig {
        @Bean(destroyMethod = "close")
        BitcoinClient bitcoinClient() {
            return unreachableClient();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MultipleClientsConfig {
        @Bean(destroyMethod = "close")
        BitcoinClient bitcoinClient0() {
            return unreachableClient();
        }

        @Bean(destroyMethod = "close")
        BitcoinClient bitcoinClient1() {
            return unreachableClient();
        }
    }

    @Test
    void healthContributorIsNotSuppressedByUnrelatedBeanNames() {
        this.contextRunner.withUserConfiguration(SingleClientConfig.class)
                .withBean("hiddenServiceHealthIndicator", HealthIndicator.class, () -> () -> Health.up().build())
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.containsBean("bitcoinJsonRpcHealthContributor"), is(true));
                });
    }

    @Test
    void healthContributorBacksOffForUserDefinedBean() {
        HealthIndicator userDefined = () -> Health.up().build();

        this.contextRunner.withUserConfiguration(SingleClientConfig.class)
                .withBean("bitcoinJsonRpcHealthContributor", HealthContributor.class, () -> userDefined)
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.getBean("bitcoinJsonRpcHealthContributor"), is(sameInstance(userDefined)));
                });
    }

    @Test
    void itShouldStartWithMultipleClients() {
        this.contextRunner.withUserConfiguration(MultipleClientsConfig.class)
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    // beans requiring a single client back off ...
                    assertThat(context.getBeansOfType(CacheFacade.class).values(), is(empty()));
                    assertThat(context.getBeansOfType(BitcoinJsonRpcMetricsConfiguration.BitcoinJsonRpcClientMetrics.class).values(), is(empty()));
                    // ... but health supports multiple clients
                    assertThat(context.containsBean("bitcoinJsonRpcHealthContributor"), is(true));
                });
    }

    @Test
    void itShouldCreateSingleClientBeans() {
        this.contextRunner.withUserConfiguration(SingleClientConfig.class)
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.getBeansOfType(CacheFacade.class).values(), hasSize(1));
                    assertThat(context.getBeansOfType(BitcoinJsonRpcMetricsConfiguration.BitcoinJsonRpcClientMetrics.class).values(), hasSize(1));
                });
    }

    @Test
    void allMetricsAreTaggedWithNetworkAndFallBackToNegativeValueOnError() {
        try (BitcoinClient client = unreachableClient()) {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            new BitcoinJsonRpcMetricsConfiguration.BitcoinJsonRpcClientMetrics(client).bindTo(registry);

            List<Meter> meters = registry.getMeters();
            assertThat(meters, hasSize(19));

            for (Meter meter : meters) {
                String name = meter.getId().getName();
                assertThat(name, meter.getId().getTag("network"), is(BitcoinNetwork.REGTEST.id()));
                // the node is not reachable: every gauge must fall back to -1
                assertThat(name, registry.get(name).gauge().value(), is(-1d));
            }
        }
    }
}
