package org.tbk.electrum;

import java.net.URI;
import java.time.Duration;

import static com.google.common.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

/**
 * Creates clients connecting to the json rpc interface of an electrum daemon via http.
 */
public class ElectrumClientFactory {

    /**
     * Upper bound for establishing a TCP connection to the daemon.
     */
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(30);

    /**
     * Upper bound for a single request, i.e. until the response has been received.
     */
    private static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(60);

    private final Duration connectTimeout;

    private final Duration requestTimeout;

    public ElectrumClientFactory() {
        this(DEFAULT_CONNECT_TIMEOUT, DEFAULT_REQUEST_TIMEOUT);
    }

    public ElectrumClientFactory(Duration connectTimeout, Duration requestTimeout) {
        this.connectTimeout = requirePositive(connectTimeout, "connectTimeout");
        this.requestTimeout = requirePositive(requestTimeout, "requestTimeout");
    }

    public ElectrumDaemon create(URI uri, String username, String password) {
        return new ElectrumDaemonImpl(new JsonRpcClient(uri, username, password, connectTimeout, requestTimeout));
    }

    Duration connectTimeout() {
        return connectTimeout;
    }

    Duration requestTimeout() {
        return requestTimeout;
    }

    private static Duration requirePositive(Duration value, String name) {
        requireNonNull(value, "'%s' must not be null".formatted(name));
        checkArgument(value.isPositive(), "'%s' must be positive", name);
        return value;
    }
}
