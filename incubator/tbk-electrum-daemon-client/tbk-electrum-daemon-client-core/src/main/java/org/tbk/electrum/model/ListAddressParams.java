package org.tbk.electrum.model;

import lombok.Builder;
import lombok.Value;

import org.jspecify.annotations.Nullable;

@Value
@Builder
public class ListAddressParams {
    public static ListAddressParams all() {
        return builder().build();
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
}
