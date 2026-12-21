package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Value
@Builder
public class OnchainHistory {


    @Singular("addTransaction")
    List<Transaction> transactions;

    @Value
    @Builder
    public static class Transaction {

        /**
         * The wallet balance after the transaction takes effect.
         *
         * <p>This can be negative for a short time while electrum is syncing:
         * if an output is received and spent in the same block, electrum might
         * see the outgoing transaction before the incoming one.
         */
        @NonNull
        TxoValue balance;

        /**
         * The value of the transaction from the wallets point of view:
         * positive for incoming, negative for outgoing transactions.
         */
        @NonNull
        TxoValue value;

        @NonNull
        String txHash;

        long confirmations;

        /**
         * When the transaction has been first seen on the network.
         * Missing while electrum is not fully up-to-date.
         */
        @Nullable
        Instant timestamp;

        @Nullable
        Long height;

        boolean incoming;

        @Nullable
        String label;

        @Nullable
        Integer txPosInBlock;

        @Singular("addInput")
        List<HistoryTxInput> inputs;

        @Singular("addOutput")
        List<HistoryTxOutput> outputs;

        public Optional<Instant> getTimestamp() {
            return Optional.ofNullable(timestamp);
        }

        public Optional<Integer> getTxPosInBlock() {
            return Optional.ofNullable(txPosInBlock);
        }

        public Optional<Long> getHeight() {
            return Optional.ofNullable(height);
        }

        public Optional<String> getLabel() {
            return Optional.ofNullable(label);
        }
    }

    @Value
    @Builder
    public static class HistoryTxInput {
        @NonNull
        String txHash;

        long outputIndex;
    }

    @Value
    @Builder
    public static class HistoryTxOutput {

        @NonNull
        TxoValue value;

        @Nullable
        String address;

        public Optional<String> getAddress() {
            return Optional.ofNullable(address);
        }
    }
}
