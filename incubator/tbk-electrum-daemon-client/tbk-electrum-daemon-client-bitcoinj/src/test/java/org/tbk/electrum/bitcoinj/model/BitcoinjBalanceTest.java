package org.tbk.electrum.bitcoinj.model;

import org.bitcoinj.base.Coin;
import org.junit.jupiter.api.Test;
import org.tbk.electrum.model.Balance;
import org.tbk.electrum.model.TxoValue;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class BitcoinjBalanceTest {

    @Test
    void itShouldSumUpToTotal() {
        BitcoinjBalance balance = BitcoinjBalance.from(Balance.builder()
                .confirmed(TxoValue.of(1L))
                .unconfirmed(TxoValue.of(20L))
                .unmatured(TxoValue.of(300L))
                .lightning(TxoValue.of(4_000L))
                .build());

        assertThat(balance.getLightning(), is(Coin.valueOf(4_000L)));
        assertThat(balance.getSpendable(), is(Coin.valueOf(21L)));
        assertThat(balance.getTotalOnChain(), is(Coin.valueOf(321L)));
        assertThat(balance.getTotal(), is(balance.getTotalOnChain().add(balance.getLightning())));
    }
}
