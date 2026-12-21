package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.util.Optional;

@Value
@Builder
public class TxHashAndBlockHeight {

    @NonNull
    String txHash;

    Long height;

    boolean confirmed;
    boolean inMempool;
    boolean allInputsConfirmed;

    public Optional<Long> getHeight() {
        return Optional.ofNullable(height);
    }
}
