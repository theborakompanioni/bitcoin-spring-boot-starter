package org.tbk.spring.testcontainer.electrumd.config;

import com.google.common.collect.ImmutableMap;
import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import org.testcontainers.utility.DockerImageName;

import org.jspecify.annotations.Nullable;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.util.Objects.requireNonNullElse;
import static java.util.Objects.requireNonNullElseGet;
import static org.tbk.spring.testcontainer.electrumd.config.ElectrumDaemonContainerProperties.ELECTRUM_NETWORK_ENV_NAME;

@Value
@Builder(toBuilder = true)
public class ElectrumDaemonContainerConfig {

    // currently only the image from "theborakompanioni" is supported
    static final String DEFAULT_DOCKER_IMAGE_NAME = "ghcr.io/theborakompanioni/electrum-daemon:4.8.4@sha256:0dbc0ed6f6c5ef73371f927a36710fafd2ebe0c8d5db4034a8ea0b2ee6d78f5b";
    static final DockerImageName defaultDockerImageName = DockerImageName.parse(DEFAULT_DOCKER_IMAGE_NAME);

    // the container entrypoint starts electrum (python) once for every config entry before starting the daemon,
    // which can easily take longer than the default timeout of 60 seconds on machines with high cpu load (e.g. CI).
    static final Duration DEFAULT_STARTUP_TIMEOUT = Duration.ofMinutes(5);

    private static final Map<String, String> defaultEnvironment = ImmutableMap.<String, String>builder()
            .put(ELECTRUM_NETWORK_ENV_NAME, "regtest")
            .put("ELECTRUM_CONFIG_AUTO_CONNECT", "true")
            .put("ELECTRUM_CONFIG_LOG_TO_FILE", "true")
            .put("ELECTRUM_CONFIG_CHECK_UPDATES", "false")
            .put("ELECTRUM_CONFIG_DONT_SHOW_TESTNET_WARNING", "true")
            .build();

    @Singular("addEnvVar")
    Map<String, String> environment;

    @Nullable
    WalletParams defaultWallet;

    @Singular("addWallet")
    List<String> wallets;

    @Nullable
    String server;

    @Nullable
    ProxyParams proxy;

    @Nullable
    DockerImageName dockerImageName;

    /**
     * The maximum time to wait for the container to be ready.
     * The default of testcontainers (60 seconds) is used if explicitly set to {@code null}.
     */
    @Nullable
    @Builder.Default
    Duration startupTimeout = DEFAULT_STARTUP_TIMEOUT;

    /**
     * A delay to retry loading a wallet if the first attempt failed.
     * This provides some time to the daemon to start before trying to load a wallet again.
     * 5 seconds seems to be enough. Increase on demand.
     */
    @Builder.Default
    Duration loadWalletRetryDelay = Duration.ofSeconds(5);

    public Optional<WalletParams> getDefaultWallet() {
        return Optional.ofNullable(defaultWallet);
    }

    public List<String> getWallets() {
        return Collections.unmodifiableList(requireNonNullElseGet(wallets, Collections::emptyList));
    }

    public Optional<String> getServer() {
        return Optional.ofNullable(server);
    }

    public Optional<ProxyParams> getProxy() {
        return Optional.ofNullable(proxy);
    }

    public Optional<Duration> getStartupTimeout() {
        return Optional.ofNullable(startupTimeout);
    }

    public DockerImageName getDockerImageName() {
        return requireNonNullElse(dockerImageName, defaultDockerImageName);
    }

    public Map<String, String> getEnvironment() {
        return ImmutableMap.<String, String>builder()
                .putAll(defaultEnvironment)
                .putAll(environment)
                .buildKeepingLast();
    }

    public String getNetwork() {
        return environment.getOrDefault(ELECTRUM_NETWORK_ENV_NAME, defaultEnvironment.get(ELECTRUM_NETWORK_ENV_NAME));
    }

    @Value
    @Builder
    public static class WalletParams {
        @NonNull
        String walletPath;

        @Nullable
        String password;

        public Optional<String> getPassword() {
            return Optional.ofNullable(password);
        }
    }

    @Value
    @Builder
    public static class ProxyParams {
        @NonNull
        String proxy;

        @Nullable
        String user;

        @Nullable
        String password;

        public Optional<String> getUser() {
            return Optional.ofNullable(user);
        }

        public Optional<String> getPassword() {
            return Optional.ofNullable(password);
        }
    }
}
