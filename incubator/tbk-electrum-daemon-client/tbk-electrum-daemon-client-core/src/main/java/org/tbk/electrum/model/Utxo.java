package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.util.Optional;

@Value
@Builder
public class Utxo {


    long height;

    @NonNull
    String txHash;

    int txPos;

    @NonNull
    TxoValue value;

    @Nullable
    String address;

    public Outpoint getOutpoint() {
        return Outpoint.of(txHash, txPos);
    }

    public Optional<String> getAddress() {
        return Optional.ofNullable(address);
    }
}
