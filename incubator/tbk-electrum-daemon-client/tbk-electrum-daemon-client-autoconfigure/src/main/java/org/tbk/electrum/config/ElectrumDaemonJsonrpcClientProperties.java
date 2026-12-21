package org.tbk.electrum.config;

import com.google.common.base.Strings;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

import java.time.Duration;

/**
 * Properties are named according to electrum config file.
 *
 * <p>e.g.
 * {
 * "enabled": true,
 * "rpchost": "0.0.0.0",
 * "rpcport": 7000,
 * "rpcuser": "myrpcuser",
 * "rpcpassword": "correct horse battery staple"
 * }
 */
@ConfigurationProperties(prefix = "org.tbk.bitcoin.electrum-daemon.jsonrpc")
@Getter
public class ElectrumDaemonJsonrpcClientProperties implements Validator {

    /**
     * Whether a client should be enabled.
     */
    private final boolean enabled;

    /**
     * IP address or hostname including http:// or https://
     * where electrum daemon is reachable
     * e.g. "http://localhost", "https://192.168.0.2", etc.
     */
    private final String rpchost;

    /**
     * Port where electrum daemon is listening.
     */
    private final int rpcport;

    /**
     * RPC username.
     */
    private final String rpcuser;

    /**
     * RPC password.
     */
    private final String rpcpassword;

    /**
     * Upper bound for establishing a connection to the daemon.
     */
    private final Duration connectTimeout;

    /**
     * Upper bound for a single request.
     */
    private final Duration requestTimeout;

    public ElectrumDaemonJsonrpcClientProperties(boolean enabled,
                                                 String rpchost,
                                                 int rpcport,
                                                 String rpcuser,
                                                 String rpcpassword,
                                                 @DefaultValue("30s") Duration connectTimeout,
                                                 @DefaultValue("60s") Duration requestTimeout) {
        this.enabled = enabled;
        this.rpchost = rpchost;
        this.rpcport = rpcport;
        this.rpcuser = rpcuser;
        this.rpcpassword = rpcpassword;
        this.connectTimeout = connectTimeout;
        this.requestTimeout = requestTimeout;
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return clazz == ElectrumDaemonJsonrpcClientProperties.class;
    }

    @Override
    public void validate(Object target, Errors errors) {
        ElectrumDaemonJsonrpcClientProperties properties = (ElectrumDaemonJsonrpcClientProperties) target;
        if (!properties.isEnabled()) {
            return;
        }

        String host = properties.getRpchost();
        if (Strings.isNullOrEmpty(host)) {
            errors.rejectValue("rpchost", "rpchost.missing", "'rpchost' must not be empty");
        } else if (!host.startsWith("http://") && !host.startsWith("https://")) {
            String errorMessage = String.format("'rpchost' must either start with 'http://' or 'https://' - invalid value: %s", host);
            errors.rejectValue("rpchost", "rpchost.invalid", errorMessage);
        }

        int port = properties.getRpcport();
        if (port < 1 || port > 65535) {
            errors.rejectValue("rpcport", "rpcport.invalid", "'rpcport' must be between 1 and 65535 - invalid value: %d".formatted(port));
        }

        if (!properties.getConnectTimeout().isPositive()) {
            errors.rejectValue("connectTimeout", "connectTimeout.invalid", "'connectTimeout' must be positive");
        }
        if (!properties.getRequestTimeout().isPositive()) {
            errors.rejectValue("requestTimeout", "requestTimeout.invalid", "'requestTimeout' must be positive");
        }
    }
}
