package org.tbk.lightning.cln.grpc.config;

import com.google.common.base.Throwables;
import com.google.common.collect.ImmutableMap;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.tbk.lightning.cln.grpc.ClnRpcConfig;
import org.tbk.lightning.cln.grpc.client.NodeGrpc;

import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class ClnClientAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner();

    @Test
    void beansAreCreated() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-file-path=src/test/resources/cln/test-ca.pem",
                        "org.tbk.lightning.cln.grpc.client-cert-file-path=src/test/resources/cln/test-client.pem",
                        "org.tbk.lightning.cln.grpc.client-key-file-path=src/test/resources/cln/test-client-key.pem"
                )
                .run(context -> {
                    Map<String, Class<?>> beanNamesAndClasses = ImmutableMap.<String, Class<?>>builder()
                            .put("clnRpcSslContext", SslContext.class)
                            .put("clnRpcConfig", ClnRpcConfig.class)
                            .put("clnChannelBuilder", ManagedChannelBuilder.class)
                            .put("clnChannel", ManagedChannel.class)
                            .put("clnChannelShutdownHook", DisposableBean.class)
                            .put("clnNodeStub", NodeGrpc.NodeStub.class)
                            .put("clnNodeBlockingStub", NodeGrpc.NodeBlockingStub.class)
                            .put("clnNodeFutureStub", NodeGrpc.NodeFutureStub.class)
                            .build();

                    beanNamesAndClasses.forEach((name, clazz) -> {
                        assertThat(context.containsBean(name), is(true));
                        assertThat(context.getBean(clazz), is(notNullValue()));
                    });
                });
    }

    @Test
    void beansAreCreatedBase64Values() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        // same as `src/test/resources/cln/test-ca.pem` but base64-encoded
                        "org.tbk.lightning.cln.grpc.ca-cert-base64=LS0tLS1CRUdJTiBDRVJUSUZJQ0FURS0tLS0tCk1JSUJjVENDQVJlZ0F3SUJBZ0lJZDRBRENObmpwTWN3Q2dZSUtvWkl6ajBFQXdJd0ZqRVVNQklHQTFVRUF3d0wKWTJ4dUlGSnZiM1FnUTBFd0lCY05OelV3TVRBeE1EQXdNREF3V2hnUE5EQTVOakF4TURFd01EQXdNREJhTUJZeApGREFTQmdOVkJBTU1DMk5zYmlCU2IyOTBJRU5CTUZrd0V3WUhLb1pJemowQ0FRWUlLb1pJemowREFRY0RRZ0FFCjlsK2VTLzBJeGNGQkNuNk9teUVFWXhQRmZieW5NR2xuMjJwMTMxenNIZlA5ZVoyenR4bm9kZUZuSzFoKzlFY1UKcEluR2hmV3VBN29vSTFuekU5cFhMcU5OTUVzd0dRWURWUjBSQkJJd0VJSURZMnh1Z2dsc2IyTmhiR2h2YzNRdwpIUVlEVlIwT0JCWUVGTWVrNDlrSUE0QjNocDNsaW5WT1MwZC9wRXpDTUE4R0ExVWRFd0VCL3dRRk1BTUJBZjh3CkNnWUlLb1pJemowRUF3SURTQUF3UlFJZ1NZcDRYTEEwYkJ2TXZqbmNZYWRiL0UweXhnUExaZXpGTkV4WjNVWTEKbjJFQ0lRRDJReW1adklIRVludVNSUW5LT0FIRC85YnhxWGdNNWV6bDllVTZoZElQalE9PQotLS0tLUVORCBDRVJUSUZJQ0FURS0tLS0tCg==",
                        // same as `src/test/resources/cln/test-client.pem` but base64-encoded
                        "org.tbk.lightning.cln.grpc.client-cert-base64=LS0tLS1CRUdJTiBDRVJUSUZJQ0FURS0tLS0tCk1JSUJRekNCNjZBREFnRUNBZ2haLzZwV3UrWmFWekFLQmdncWhrak9QUVFEQWpBV01SUXdFZ1lEVlFRRERBdGoKYkc0Z1VtOXZkQ0JEUVRBZ0Z3MDNOVEF4TURFd01EQXdNREJhR0E4ME1EazJNREV3TVRBd01EQXdNRm93R2pFWQpNQllHQTFVRUF3d1BZMnh1SUdkeWNHTWdRMnhwWlc1ME1Ga3dFd1lIS29aSXpqMENBUVlJS29aSXpqMERBUWNEClFnQUV4aHRITWhPemE5UnAwdzk1UCtKdzRwL1o4eHZVeVJDTXpEREFrUUdsUkhQZ3lWVkluTzhxYngxdnpZblIKaHlWSmNOV1JXTjRFR1dBcDVpSWtRRFB6STZNZE1Cc3dHUVlEVlIwUkJCSXdFSUlEWTJ4dWdnbHNiMk5oYkdodgpjM1F3Q2dZSUtvWkl6ajBFQXdJRFJ3QXdSQUlnRVFDbVhkQ2p1SG1JaHJGaElsWlo5aithbE5GQ3ZrZ2FPeTBkCkJwNHFZUjRDSUh1Z3Ivc2lnUSt2N2s4czNueEZDYXdNWXRyVGFQb0U1TFpJb1lvWDhqZXYKLS0tLS1FTkQgQ0VSVElGSUNBVEUtLS0tLQ==",
                        // same as `src/test/resources/cln/test-client-key.pem` but base64-encoded
                        "org.tbk.lightning.cln.grpc.client-key-base64=LS0tLS1CRUdJTiBQUklWQVRFIEtFWS0tLS0tCk1JR0hBZ0VBTUJNR0J5cUdTTTQ5QWdFR0NDcUdTTTQ5QXdFSEJHMHdhd0lCQVFRZzFJOTRkZWE2WGxZMFpLZDEKYjFYNWtLdFlIYk1jZGtiMndNa0VpUzhpWTgyaFJBTkNBQVRHRzBjeUU3TnIxR25URDNrLzRuRGluOW56RzlUSgpFSXpNTU1DUkFhVkVjK0RKVlVpYzd5cHZIVy9OaWRHSEpVbHcxWkZZM2dRWllDbm1JaVJBTS9NagotLS0tLUVORCBQUklWQVRFIEtFWS0tLS0t"
                )
                .run(context -> {
                    Map<String, Class<?>> beanNamesAndClasses = ImmutableMap.<String, Class<?>>builder()
                            .put("clnNodeBlockingStub", NodeGrpc.NodeBlockingStub.class)
                            .build();

                    beanNamesAndClasses.forEach((name, clazz) -> {
                        assertThat(context.containsBean(name), is(true));
                        assertThat(context.getBean(clazz), is(notNullValue()));
                    });
                });
    }

    @Test
    void beansAreCreatedMixedValues() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-file-path=src/test/resources/cln/test-ca.pem",
                        "org.tbk.lightning.cln.grpc.client-cert-file-path=src/test/resources/cln/test-client.pem",
                        // same as `src/test/resources/cln/test-client-key.pem` but base64-encoded
                        "org.tbk.lightning.cln.grpc.client-key-base64=LS0tLS1CRUdJTiBQUklWQVRFIEtFWS0tLS0tCk1JR0hBZ0VBTUJNR0J5cUdTTTQ5QWdFR0NDcUdTTTQ5QXdFSEJHMHdhd0lCQVFRZzFJOTRkZWE2WGxZMFpLZDEKYjFYNWtLdFlIYk1jZGtiMndNa0VpUzhpWTgyaFJBTkNBQVRHRzBjeUU3TnIxR25URDNrLzRuRGluOW56RzlUSgpFSXpNTU1DUkFhVkVjK0RKVlVpYzd5cHZIVy9OaWRHSEpVbHcxWkZZM2dRWllDbm1JaVJBTS9NagotLS0tLUVORCBQUklWQVRFIEtFWS0tLS0t"
                )
                .run(context -> {
                    Map<String, Class<?>> beanNamesAndClasses = ImmutableMap.<String, Class<?>>builder()
                            .put("clnNodeBlockingStub", NodeGrpc.NodeBlockingStub.class)
                            .build();

                    beanNamesAndClasses.forEach((name, clazz) -> {
                        assertThat(context.containsBean(name), is(true));
                        assertThat(context.getBean(clazz), is(notNullValue()));
                    });
                });
    }

    @Test
    void noBeansAreCreated() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.enabled=false"
                )
                .run(context -> {
                    assertThat(context.containsBean("clnRpcConfig"), is(false));
                    assertThat(context.containsBean("clnNodeStub"), is(false));
                    assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean(NodeGrpc.NodeStub.class));
                });
    }

    @Test
    void errorIfCertFileIsMissing() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-file-path=src/test/resources/cln/test-ca-missing.pem",
                        "org.tbk.lightning.cln.grpc.client-cert-file-path=/dev/null",
                        "org.tbk.lightning.cln.grpc.client-key-file-path=/dev/null"
                ).run(context -> {
                    Throwable startupFailure = context.getStartupFailure();
                    assertThat(startupFailure, is(notNullValue()));

                    Throwable rootCause = Throwables.getRootCause(startupFailure);
                    assertThat(rootCause.getMessage(), is("'caCertFile' must exist"));
                });
    }

    @Test
    void errorIfCertFileIsInvalid() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-file-path=/dev/null",
                        "org.tbk.lightning.cln.grpc.client-cert-file-path=/dev/null",
                        "org.tbk.lightning.cln.grpc.client-key-file-path=/dev/null"
                ).run(context -> {
                    Throwable startupFailure = context.getStartupFailure();
                    assertThat(startupFailure, is(notNullValue()));

                    Throwable rootCause = Throwables.getRootCause(startupFailure);
                    assertThat(rootCause, instanceOf(CertificateException.class));
                    assertThat(rootCause.getMessage(), is("found no certificates in input stream"));
                });
    }


    @Test
    void errorIfCertBase64Invalid() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-base64=$invalid$",
                        "org.tbk.lightning.cln.grpc.client-cert-base64=yv66vg==",
                        "org.tbk.lightning.cln.grpc.client-key-base64=yv66vg=="
                ).run(context -> {
                    Throwable startupFailure = context.getStartupFailure();
                    assertThat(startupFailure, is(notNullValue()));

                    Throwables.getCausalChain(startupFailure).stream()
                            .filter(it -> "Error while decoding 'caCertBase64'".equals(it.getMessage()))
                            .findFirst()
                            .orElseThrow(() -> new IllegalStateException("Expected exception not found"));

                    Throwable rootCause = Throwables.getRootCause(startupFailure);
                    assertThat(rootCause.getMessage(), is("Illegal base64 character 24"));
                });
    }

    @Test
    void errorIfClientCertBase64Invalid() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-base64=yv66vg==",
                        "org.tbk.lightning.cln.grpc.client-cert-base64=$invalid$",
                        "org.tbk.lightning.cln.grpc.client-key-base64=yv66vg=="
                ).run(context -> {
                    Throwable startupFailure = context.getStartupFailure();
                    assertThat(startupFailure, is(notNullValue()));

                    Throwables.getCausalChain(startupFailure).stream()
                            .filter(it -> "Error while decoding 'clientCertBase64'".equals(it.getMessage()))
                            .findFirst()
                            .orElseThrow(() -> new IllegalStateException("Expected exception not found"));
                });
    }

    @Test
    void errorIfClientKeyFileIsMissing() {
        this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                .withPropertyValues(
                        "org.tbk.lightning.cln.grpc.host=localhost",
                        "org.tbk.lightning.cln.grpc.port=10001",
                        "org.tbk.lightning.cln.grpc.ca-cert-file-path=src/test/resources/cln/test-ca.pem",
                        "org.tbk.lightning.cln.grpc.client-cert-file-path=src/test/resources/cln/test-client.pem",
                        "org.tbk.lightning.cln.grpc.client-key-file-path=src/test/resources/cln/test-client-key-missing.pem"
                ).run(context -> {
                    Throwable startupFailure = context.getStartupFailure();
                    assertThat(startupFailure, is(notNullValue()));

                    Throwable rootCause = Throwables.getRootCause(startupFailure);
                    assertThat(rootCause.getMessage(), is("'clientKeyFile' must exist"));
                });
    }

    private static final String[] VALID_PROPERTIES = {
            "org.tbk.lightning.cln.grpc.host=localhost",
            "org.tbk.lightning.cln.grpc.port=10001",
            "org.tbk.lightning.cln.grpc.ca-cert-file-path=src/test/resources/cln/test-ca.pem",
            "org.tbk.lightning.cln.grpc.client-cert-file-path=src/test/resources/cln/test-client.pem",
            "org.tbk.lightning.cln.grpc.client-key-file-path=src/test/resources/cln/test-client-key.pem"
    };

    private static final AtomicReference<Boolean> channelShutdownOnStubUserDestroy = new AtomicReference<>();

    /**
     * A bean using a stub - registered before the auto-configuration (like any application bean).
     */
    @Configuration(proxyBeanMethods = false)
    static class StubUserConfiguration {
        @Bean
        DisposableBean stubUser(NodeGrpc.NodeBlockingStub stub) {
            return () -> channelShutdownOnStubUserDestroy.set(((ManagedChannel) stub.getChannel()).isShutdown());
        }
    }

    @Test
    void channelIsShutdownAfterBeansUsingIt() {
        channelShutdownOnStubUserDestroy.set(null);

        this.contextRunner.withUserConfiguration(StubUserConfiguration.class, ClnClientAutoConfiguration.class)
                .withPropertyValues(VALID_PROPERTIES)
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    ManagedChannel channel = context.getBean("clnChannel", ManagedChannel.class);
                    assertThat(channel.isShutdown(), is(false));

                    context.close();

                    assertThat(channelShutdownOnStubUserDestroy.get(), is(false));
                    assertThat(channel.isTerminated(), is(true));
                });
    }

    @Test
    void userProvidedChannelIsNotShutdownByAutoConfiguration() {
        ManagedChannel userChannel = ManagedChannelBuilder.forAddress("localhost", 10001).usePlaintext().build();
        try {
            this.contextRunner.withUserConfiguration(ClnClientAutoConfiguration.class)
                    .withBean("clnChannel", ManagedChannel.class, () -> userChannel, bd -> bd.setDestroyMethodName(""))
                    .withPropertyValues(VALID_PROPERTIES)
                    .run(context -> {
                        assertThat(context.getStartupFailure(), is(nullValue()));
                        assertThat(context.getBean(NodeGrpc.NodeBlockingStub.class).getChannel(), is(sameInstance(userChannel)));
                        assertThat(context.getBeansOfType(ManagedChannel.class).size(), is(1));

                        context.close();

                        assertThat(userChannel.isShutdown(), is(false));
                    });
        } finally {
            userChannel.shutdownNow();
        }
    }

    @Test
    void channelOwnerForcesShutdownIfChannelDoesNotTerminateInTime() throws InterruptedException {
        ManagedChannel channel = mock(ManagedChannel.class);
        when(channel.awaitTermination(anyLong(), any())).thenReturn(false);
        when(channel.shutdownNow()).thenReturn(channel);

        new ClnClientAutoConfiguration.ClnChannelOwner(channel, Duration.ofMillis(1)).destroy();

        verify(channel).shutdown();
        verify(channel).shutdownNow();
        // waits for graceful termination and again after forcing the shutdown
        verify(channel, times(2)).awaitTermination(anyLong(), any());
    }

    @Test
    void channelOwnerDoesNotForceShutdownIfChannelTerminatesInTime() throws InterruptedException {
        ManagedChannel channel = mock(ManagedChannel.class);
        when(channel.awaitTermination(anyLong(), any())).thenReturn(true);

        new ClnClientAutoConfiguration.ClnChannelOwner(channel, Duration.ofSeconds(1)).destroy();

        verify(channel).shutdown();
        verify(channel, never()).shutdownNow();
    }
}
