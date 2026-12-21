package org.tbk.electrum.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.tbk.electrum.ElectrumClientFactory;
import org.tbk.electrum.ElectrumDaemon;

import java.net.URI;
import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ElectrumDaemonJsonrpcClientAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ElectrumDaemonJsonrpcClientAutoConfiguration.class)
            .withPropertyValues(
                    "org.tbk.bitcoin.electrum-daemon.jsonrpc.enabled=true",
                    "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpchost=http://localhost",
                    "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpcport=7000",
                    "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpcuser=test",
                    "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpcpassword=test"
            );

    @Test
    void beansAreCreated() {
        this.contextRunner.run(context -> {
            assertThat(context.getBean(ElectrumDaemon.class), is(notNullValue()));

            ElectrumDaemonJsonrpcConfig config = context.getBean(ElectrumDaemonJsonrpcConfig.class);
            assertThat(config.getUri(), is(URI.create("http://localhost:7000")));
            assertThat(config.getUsername(), is("test"));
            assertThat(config.getPassword(), is("test"));
            assertThat(config.getConnectTimeout(), is(ElectrumClientFactory.DEFAULT_CONNECT_TIMEOUT));
            assertThat(config.getRequestTimeout(), is(ElectrumClientFactory.DEFAULT_REQUEST_TIMEOUT));
        });
    }

    @Test
    void noBeansAreCreated() {
        new ApplicationContextRunner()
                .withUserConfiguration(ElectrumDaemonJsonrpcClientAutoConfiguration.class)
                .withPropertyValues("org.tbk.bitcoin.electrum-daemon.jsonrpc.enabled=false")
                .run(context -> {
                    assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(ElectrumDaemon.class));
                    assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(ElectrumDaemonJsonrpcConfig.class));
                });
    }

    @Test
    void itShouldApplyTimeouts() {
        this.contextRunner.withPropertyValues(
                "org.tbk.bitcoin.electrum-daemon.jsonrpc.connect-timeout=5s",
                "org.tbk.bitcoin.electrum-daemon.jsonrpc.request-timeout=2m"
        ).run(context -> {
            ElectrumDaemonJsonrpcConfig config = context.getBean(ElectrumDaemonJsonrpcConfig.class);
            assertThat(config.getConnectTimeout(), is(Duration.ofSeconds(5)));
            assertThat(config.getRequestTimeout(), is(Duration.ofMinutes(2)));
        });
    }

    @Test
    void itShouldApplyCustomizers() {
        this.contextRunner.withBean(ElectrumDaemonJsonrpcConfigBuilderCustomizer.class, () -> builder -> builder
                .host("https://example.com")
                .port(50001)
                .requestTimeout(Duration.ofSeconds(3))
        ).run(context -> {
            ElectrumDaemonJsonrpcConfig config = context.getBean(ElectrumDaemonJsonrpcConfig.class);
            assertThat(config.getUri(), is(URI.create("https://example.com:50001")));
            assertThat(config.getRequestTimeout(), is(Duration.ofSeconds(3)));
        });
    }

    @Test
    void itShouldFailOnMissingHost() {
        assertStartupFails("'rpchost' must not be empty", "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpchost=");
    }

    @Test
    void itShouldFailOnInvalidScheme() {
        assertStartupFails("must either start with 'http://' or 'https://'", "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpchost=tcp://localhost");
        assertStartupFails("must either start with 'http://' or 'https://'", "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpchost=localhost");
    }

    @Test
    void itShouldFailOnInvalidPort() {
        assertStartupFails("'rpcport' must be between 1 and 65535", "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpcport=0");
        assertStartupFails("'rpcport' must be between 1 and 65535", "org.tbk.bitcoin.electrum-daemon.jsonrpc.rpcport=65536");
    }

    @Test
    void itShouldFailOnNonPositiveTimeouts() {
        assertStartupFails("'connectTimeout' must be positive", "org.tbk.bitcoin.electrum-daemon.jsonrpc.connect-timeout=0s");
        assertStartupFails("'requestTimeout' must be positive", "org.tbk.bitcoin.electrum-daemon.jsonrpc.request-timeout=-1s");
    }

    @Test
    void itShouldFailOnInvalidHostFromCustomizer() {
        this.contextRunner.withBean(ElectrumDaemonJsonrpcConfigBuilderCustomizer.class, () -> builder -> builder.host("localhost"))
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(notNullValue()));
                    assertThat(rootCauseMessage(context.getStartupFailure()), containsString("must start with 'http://' or 'https://'"));
                });
    }

    private void assertStartupFails(String expectedMessage, String... properties) {
        this.contextRunner.withPropertyValues(properties).run(context -> {
            assertThat(context.getStartupFailure(), is(notNullValue()));
            assertThat(allMessages(context.getStartupFailure()), containsString(expectedMessage));
        });
    }

    private static String allMessages(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable it = t; it != null; it = it.getCause()) {
            sb.append(it.getMessage()).append('\n');
        }
        return sb.toString();
    }

    private static String rootCauseMessage(Throwable t) {
        Throwable it = t;
        while (it.getCause() != null) {
            it = it.getCause();
        }
        return it.getMessage();
    }
}
