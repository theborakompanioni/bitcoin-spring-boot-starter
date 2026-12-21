package org.tbk.electrum.model;

import com.google.common.base.MoreObjects;
import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

@Value
@Builder
public class Balance {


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
