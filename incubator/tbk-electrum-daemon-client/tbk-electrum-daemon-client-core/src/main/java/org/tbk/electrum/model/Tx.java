package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Value
@Builder
public class Tx {


    long locktime;

    @Singular("addInput")
    List<TxInput> inputs;

    @Singular("addOutput")
    List<TxOutput> outputs;

    @Value
    @Builder
    public static class TxInput {
        @NonNull
        String txHash;

        long outputIndex;

        long sequenceNumber;

        @Nullable
        String address;

        @Nullable
        String unlockingScript;

        @Nullable
        List<String> witness;

        @Nullable
        TxoValue value;

        public Optional<TxoValue> getValue() {
            return Optional.ofNullable(value);
        }

        public Optional<String> getAddress() {
            return Optional.ofNullable(address);
        }

        public Optional<String> getUnlockingScript() {
            return Optional.ofNullable(unlockingScript);
        }

        public Optional<List<String>> getWitness() {
            return Optional.ofNullable(witness)
                    .map(it -> Collections.unmodifiableList(witness));
        }
    }

    @Value
    @Builder
    public static class TxOutput {
        @NonNull
        TxoValue value;

        @NonNull
        String lockingScript;

        @Nullable
        String address;

        public Optional<String> getAddress() {
            return Optional.ofNullable(address);
        }
    }
}
