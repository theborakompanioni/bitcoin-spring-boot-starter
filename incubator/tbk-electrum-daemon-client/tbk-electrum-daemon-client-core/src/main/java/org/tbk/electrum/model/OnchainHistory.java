package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;
import org.tbk.electrum.rpc.command.OnchainHistoryResponse;

import javax.annotation.Nullable;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Value
@Builder
public class OnchainHistory {
    public static OnchainHistory from(List<OnchainHistoryResponse.HistoricTransaction> val) {
        return OnchainHistory.builder()
                .transactions(val.stream()
                        .map(OnchainHistory.Transaction::from)
                        .toList())
                .build();
    }


    @Singular("addTransaction")
    List<Transaction> transactions;

    @Value
    @Builder
    public static class Transaction {
        public static Transaction from(OnchainHistoryResponse.HistoricTransaction val) {
            List<OnchainHistory.HistoryTxInput> inputsOrEmpty = Optional.ofNullable(val.getInputs())
                    .map(inputs -> inputs.stream()
                            .map(input -> OnchainHistory.HistoryTxInput.builder()
                                    .txHash(input.getPrevoutHash())
                                    .outputIndex(input.getPrevoutN())
                                    .build())
                            .toList())
                    .orElseGet(Collections::emptyList);

            List<OnchainHistory.HistoryTxOutput> outputsOrEmpty = Optional.ofNullable(val.getOutputs())
                    .map(outputs -> outputs.stream()
                            .map(output -> OnchainHistory.HistoryTxOutput.builder()
                                    .value(TxoValue.of(output.getValueSat()))
                                    .address(output.getAddress())
                                    .build())
                            .toList())
                    .orElseGet(Collections::emptyList);

            Instant timestampOrNull = Optional.ofNullable(val.getTimestamp())
                    .map(Instant::ofEpochSecond)
                    .orElse(null);

            return OnchainHistory.Transaction.builder()
                    .balance(TxoValue.ofBtc(val.getBalance()))
                    .txHash(val.getTxId())
                    .value(TxoValue.ofBtc(val.getValue()))
                    .incoming(val.isIncoming())
                    .confirmations(val.getConfirmations())
                    .timestamp(timestampOrNull)
                    .height(val.getHeight())
                    .label(val.getLabel())
                    .txPosInBlock(val.getTxPosInBlock())
                    .inputs(inputsOrEmpty)
                    .outputs(outputsOrEmpty)
                    .build();
        }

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
