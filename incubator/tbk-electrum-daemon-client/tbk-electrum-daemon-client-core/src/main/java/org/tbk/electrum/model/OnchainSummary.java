package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.rpc.command.OnchainCapitalGainsResponse;

@Value
@Builder
public class OnchainSummary {
    public static OnchainSummary from(OnchainCapitalGainsResponse val) {
        return OnchainSummary.builder()
                .startBalance(val.getBegin().map(OnchainCapitalGainsResponse.PointInTimeStats::getBalance).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .endBalance(val.getEnd().map(OnchainCapitalGainsResponse.PointInTimeStats::getBalance).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .incoming(val.getFlow().map(OnchainCapitalGainsResponse.FlowStats::getIncoming).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .outgoing(val.getFlow().map(OnchainCapitalGainsResponse.FlowStats::getOutgoing).map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .build();
    }

    @NonNull
    TxoValue startBalance;

    @NonNull
    TxoValue endBalance;

    @NonNull
    TxoValue incoming;

    @NonNull
    TxoValue outgoing;
}
