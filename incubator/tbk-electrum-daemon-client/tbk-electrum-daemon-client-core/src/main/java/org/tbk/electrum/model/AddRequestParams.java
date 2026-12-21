package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.time.Duration;

@Value
@Builder
public class AddRequestParams {

    @NonNull
    TxoValue amount;

    @Nullable
    String memo;

    @Nullable
    Duration expiry;

    @Builder.Default
    @Nullable
    Boolean force = Boolean.TRUE;
}
