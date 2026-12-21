package org.tbk.electrum.model;

import com.google.common.base.MoreObjects;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.rpc.command.AddressBalanceResponse;
import org.tbk.electrum.rpc.command.BalanceResponse;

@Value
@Builder
public class Balance {
    public static Balance from(AddressBalanceResponse val) {
        return Balance.builder()
                .confirmed(TxoValue.ofBtc(val.getConfirmed()))
                .unconfirmed(TxoValue.ofBtc(val.getUnconfirmed()))
                .build();
    }

    public static Balance from(BalanceResponse val) {
        return Balance.builder()
                .confirmed(TxoValue.ofBtc(val.getConfirmed()))
                .unconfirmed(val.getUnconfirmed().map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .unmatured(val.getUnmatured().map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .lightning(val.getLightning().map(TxoValue::ofBtc).orElseGet(TxoValue::zero))
                .build();
    }

    public static Balance zero() {
        return Balance.builder()
                .confirmed(TxoValue.zero())
                .build();
    }

    @NonNull
    TxoValue confirmed;

    @NonNull
    @Builder.Default
    TxoValue unconfirmed = TxoValue.zero();

    @NonNull
    @Builder.Default
    TxoValue unmatured = TxoValue.zero();

    @NonNull
    @Builder.Default
    TxoValue lightning = TxoValue.zero();

    public TxoValue getTotal() {
        return TxoValue.of(getTotalOnChain().getValue() + lightning.getValue());
    }

    public TxoValue getSpendable() {
        return TxoValue.of(confirmed.getValue() + unconfirmed.getValue());
    }

    public TxoValue getTotalOnChain() {
        return TxoValue.of(confirmed.getValue() + unconfirmed.getValue() + unmatured.getValue());
    }

    @Override
    public String toString() {
        return MoreObjects.toStringHelper(this)
                .add("total", getTotal().getValue())
                .add("spendable", getSpendable().getValue())
                .add("confirmed", confirmed.getValue())
                .add("unconfirmed", unconfirmed.getValue())
                .add("unmatured", unmatured.getValue())
                .add("lightning", lightning.getValue())
                .toString();
    }
}
