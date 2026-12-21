package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/**
 * A wallet loaded by the electrum daemon.
 */
@Value
@Builder
public class OpenWallet {
    @NonNull
    String path;

    boolean synced;

    boolean unlocked;
}
