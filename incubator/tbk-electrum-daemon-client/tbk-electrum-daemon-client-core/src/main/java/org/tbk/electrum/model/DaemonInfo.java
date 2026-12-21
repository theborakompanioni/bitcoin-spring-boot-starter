package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * Status of the electrum daemon and its connection to the electrum server.
 */
@Value
@Builder
public class DaemonInfo {
    @NonNull
    String network;

    @NonNull
    String path;

    @NonNull
    String server;

    int blockchainHeight;

    int serverHeight;

    int spvNodes;

    boolean connected;

    boolean autoConnect;

    @NonNull
    String version;
}
