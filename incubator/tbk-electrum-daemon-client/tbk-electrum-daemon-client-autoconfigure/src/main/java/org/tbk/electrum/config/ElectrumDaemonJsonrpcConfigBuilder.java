package org.tbk.electrum.config;

import lombok.Getter;
import lombok.NonNull;
import org.tbk.electrum.ElectrumClientFactory;

import java.net.URI;
import java.time.Duration;

import static com.google.common.base.Preconditions.checkArgument;

@Getter
public class ElectrumDaemonJsonrpcConfigBuilder {
    String host;

    Integer port;

    String username;

    String password;

    Duration connectTimeout = ElectrumClientFactory.DEFAULT_CONNECT_TIMEOUT;

    Duration requestTimeout = ElectrumClientFactory.DEFAULT_REQUEST_TIMEOUT;

    public ElectrumDaemonJsonrpcConfigBuilder host(@NonNull String host) {
        this.host = host;
        return this;
    }

    public ElectrumDaemonJsonrpcConfigBuilder port(int port) {
        this.port = port;
        return this;
    }

    public ElectrumDaemonJsonrpcConfigBuilder username(String username) {
        this.username = username;
        return this;
    }

    public ElectrumDaemonJsonrpcConfigBuilder password(String password) {
        this.password = password;
        return this;
    }

    public ElectrumDaemonJsonrpcConfigBuilder connectTimeout(@NonNull Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
        return this;
    }

    public ElectrumDaemonJsonrpcConfigBuilder requestTimeout(@NonNull Duration requestTimeout) {
        this.requestTimeout = requestTimeout;
        return this;
    }

    public ElectrumDaemonJsonrpcConfig build() {
        checkArgument(host != null && !host.isBlank(), "'host' must not be empty");
        checkArgument(port != null && port >= 1 && port <= 65535, "'port' must be between 1 and 65535 - invalid value: %s", port);

        URI uri = URI.create("%s:%d".formatted(host, port));
        checkArgument("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()),
                "'host' must start with 'http://' or 'https://' - invalid value: %s", host);
        checkArgument(uri.getHost() != null, "'host' must contain a hostname - invalid value: %s", host);
        checkArgument(connectTimeout.isPositive(), "'connectTimeout' must be positive");
        checkArgument(requestTimeout.isPositive(), "'requestTimeout' must be positive");

        return new ElectrumDaemonJsonrpcConfig(uri, username, password, connectTimeout, requestTimeout);
    }
}
