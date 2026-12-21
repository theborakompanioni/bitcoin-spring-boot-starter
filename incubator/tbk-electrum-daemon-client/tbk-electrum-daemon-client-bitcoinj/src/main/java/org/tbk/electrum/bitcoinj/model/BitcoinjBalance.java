package org.tbk.electrum.bitcoinj.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.bitcoinj.base.Coin;
import org.tbk.electrum.model.Balance;

@Value
@Builder
public class BitcoinjBalance {

    public static BitcoinjBalance from(Balance balance) {
        return BitcoinjBalance.builder()
                .confirmed(Coin.valueOf(balance.getConfirmed().getValue()))
                .unconfirmed(Coin.valueOf(balance.getUnconfirmed().getValue()))
                .unmatured(Coin.valueOf(balance.getUnmatured().getValue()))
                .lightning(Coin.valueOf(balance.getLightning().getValue()))
                .total(Coin.valueOf(balance.getTotal().getValue()))
                .spendable(Coin.valueOf(balance.getSpendable().getValue()))
                .build();
    }

    @NonNull
    Coin confirmed;

    @NonNull
    Coin unconfirmed;

    @NonNull
    Coin unmatured;

    @NonNull
    Coin lightning;

    @NonNull
    Coin total;

    @NonNull
    Coin spendable;

    public Coin getTotalOnChain() {
        return confirmed.plus(unconfirmed).plus(unmatured);
    }
}
