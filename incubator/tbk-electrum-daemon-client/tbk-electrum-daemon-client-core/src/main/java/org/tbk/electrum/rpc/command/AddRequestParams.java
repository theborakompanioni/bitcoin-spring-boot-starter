package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.model.TxoValue;

import javax.annotation.Nullable;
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

    @Nullable
    String walletPath;
}
