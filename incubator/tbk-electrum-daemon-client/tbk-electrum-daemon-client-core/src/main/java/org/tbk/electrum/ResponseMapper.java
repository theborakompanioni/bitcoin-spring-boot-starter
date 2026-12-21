package org.tbk.electrum;

import org.tbk.electrum.model.*;
import org.tbk.electrum.model.Tx.TxInput;
import org.tbk.electrum.model.Tx.TxOutput;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Maps responses of the daemon to model types.
 */
final class ResponseMapper {

    private ResponseMapper() {
        throw new UnsupportedOperationException();
    }

    static DaemonInfo toDaemonInfo(GetInfoResponse val) {
        return DaemonInfo.builder()
                .network(val.getNetwork())
                .path(val.getPath())
                .server(val.getServer())
                .blockchainHeight(val.getBlockchainHeight())
                .serverHeight(val.getServerHeight())
                .spvNodes(val.getSpvNodes())
                .connected(val.isConnected())
                .autoConnect(val.isAutoConnect())
                .version(val.getVersion())
                .build();
    }

    static OpenWallet toOpenWallet(ListWalletEntry val) {
        return OpenWallet.builder()
                .path(val.getPath())
                .synced(Boolean.TRUE.equals(val.getSynced()))
                .unlocked(Boolean.TRUE.equals(val.getUnlocked()))
                .build();
    }

    static PaymentRequest toPaymentRequest(AddRequestResponse val) {
        Long amount = val.getAmount();
        Long expiry = val.getExpiry();
        List<String> txids = val.getTxHashes();
        return PaymentRequest.builder()
                .id(val.getRequestId())
                .address(val.getAddress())
                .uri(val.getUri())
                .amount(amount == null || amount == 0L ? null : TxoValue.of(amount))
                .message(val.getMessage())
                .timestamp(Instant.ofEpochSecond(val.getTimestamp()))
                .expiry(Duration.ofSeconds(expiry == null ? 0L : expiry))
                .status(val.getStatus())
                .statusMessage(val.getStatusMessage())
                .txids(txids == null ? List.of() : txids)
                .build();
    }

    static Balance toBalance(AddressBalanceResponse val) {
        return Balance.builder()
                .confirmed(TxoValue.ofBtc(val.getConfirmed()))
                .unconfirmed(TxoValue.ofBtc(val.getUnconfirmed()))
                .build();
    }

    static Balance toBalance(BalanceResponse val) {
        return Balance.builder()
                .confirmed(TxoValue.ofBtc(val.getConfirmed()))
                .unconfirmed(val.getUnconfirmed().map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .unmatured(val.getUnmatured().map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .lightning(val.getLightning().map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .build();
    }

    static Feerate toFeerate(GetFeerateResponse val) {
        return Feerate.builder()
                .policy(val.getPolicy())
                .satPerKvbyte(val.getSatPerKvb())
                .build();
    }

    static OnchainHistory toOnchainHistory(List<OnchainHistoryResponse.HistoricTransaction> val) {
        return OnchainHistory.builder()
                .transactions(val.stream()
                        .map(ResponseMapper::toHistoryTransaction)
                        .toList())
                .build();
    }

    static OnchainHistory.Transaction toHistoryTransaction(OnchainHistoryResponse.HistoricTransaction val) {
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
                .txHash(val.getTxid())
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

    static OnchainSummary toOnchainSummary(OnchainCapitalGainsResponse val) {
        return OnchainSummary.builder()
                .startBalance(val.getBegin().map(OnchainCapitalGainsResponse.PointInTimeStats::getBalance).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .endBalance(val.getEnd().map(OnchainCapitalGainsResponse.PointInTimeStats::getBalance).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .incoming(val.getFlow().map(OnchainCapitalGainsResponse.FlowStats::getIncoming).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .outgoing(val.getFlow().map(OnchainCapitalGainsResponse.FlowStats::getOutgoing).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .build();
    }

    static Tx toTx(DeserializeResponse val) {
        return Tx.builder()
                .locktime(val.getLocktime())
                .inputs(val.getInputs().stream()
                        .map(ResponseMapper::toTxInput)
                        .toList())
                .outputs(val.getOutputs().stream()
                        .map(it -> TxOutput.builder()
                                .value(TxoValue.of(it.getValue()))
                                .lockingScript(it.getScriptPubKey())
                                .address(it.getAddress())
                                .build())
                        .toList())
                .build();
    }

    static TxInput toTxInput(DeserializeResponse.Input it) {
        Long value = it.getValue();
        return TxInput.builder()
                .txHash(it.getPrevoutHash())
                .outputIndex(it.getPrevoutN())
                .address(it.getAddress())
                .value(value == null ? null : TxoValue.of(value))
                .sequenceNumber(it.getSequence())
                .unlockingScript(it.getScriptSig())
                .witness(it.getWitness())
                .build();
    }

    static TxHashAndBlockHeight toTxHashAndBlockHeight(AddressHistoryResponse.Entry val) {
        long height = val.getHeight();
        return TxHashAndBlockHeight.builder()
                .txHash(val.getTxHash())
                .height(height > 0L ? height : null)
                .confirmed(height > 0L)
                .inMempool(height <= 0L)
                .allInputsConfirmed(height != -1L)
                .build();
    }

    static Utxo toUtxo(String address, AddressUnspentResponse.AddressUnspentEntry val) {
        return Utxo.builder()
                .height(val.getHeight())
                .txHash(val.getTxHash())
                .txPos(val.getTxPos())
                .value(TxoValue.of(val.getValue()))
                .address(address)
                .build();
    }

    static Utxo toUtxo(ListUnspentResponse.ListUnspentEntry val) {
        return Utxo.builder()
                .height(val.getHeight())
                .txHash(val.getPrevoutHash())
                .txPos(val.getPrevoutN())
                .value(TxoValue.ofBtc(val.getValue()))
                .address(val.getAddress())
                .build();
    }

    static Utxos toUtxos(String address, List<AddressUnspentResponse.AddressUnspentEntry> val) {
        return Utxos.builder()
                .utxos(val.stream()
                        .map(it -> toUtxo(address, it))
                        .toList())
                .build();
    }

    static Utxos toUtxos(List<ListUnspentResponse.ListUnspentEntry> val) {
        return Utxos.builder()
                .utxos(val.stream()
                        .map(ResponseMapper::toUtxo)
                        .toList())
                .build();
    }

    static Wallet toWallet(CreateResponse val) {
        return Wallet.builder()
                .seed(Seed.fromPhrase(val.getSeed()))
                .path(val.getPath())
                .build();
    }
}
