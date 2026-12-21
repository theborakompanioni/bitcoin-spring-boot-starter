package org.tbk.electrum.config;

import lombok.NonNull;
import lombok.ToString;
import lombok.Value;

import java.net.URI;
import java.time.Duration;

@Value
public class ElectrumDaemonJsonrpcConfig {
    @NonNull
    URI uri;

    @NonNull
    String username;

    @ToString.Exclude
    @NonNull
    String password;

    @NonNull
    Duration connectTimeout;

    @NonNull
    Duration requestTimeout;
}
