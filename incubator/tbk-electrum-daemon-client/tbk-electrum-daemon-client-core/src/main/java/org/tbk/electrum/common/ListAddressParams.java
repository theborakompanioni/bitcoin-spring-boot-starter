package org.tbk.electrum.common;

import lombok.Builder;
import lombok.Value;

import javax.annotation.Nullable;

@Value
@Builder
public class ListAddressParams {
    public static ListAddressParams all(@Nullable String walletPath) {
        return builder()
                .walletPath(walletPath)
                .build();
    }

    @Nullable
    Boolean receiving;
    @Nullable
    Boolean change;
    @Nullable
    Boolean frozen;
    @Nullable
    Boolean unused;
    @Nullable
    Boolean funded;

    String walletPath;
}
