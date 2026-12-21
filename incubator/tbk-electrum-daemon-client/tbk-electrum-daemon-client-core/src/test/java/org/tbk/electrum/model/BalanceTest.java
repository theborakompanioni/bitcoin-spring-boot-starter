package org.tbk.electrum.model;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.rpc.command.AddressBalanceResponse;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;

class BalanceTest {

    @Test
    void itShouldDefaultMissingValuesToZero() {
        Balance balance = Balance.builder()
                .confirmed(TxoValue.of(1L))
                .build();

        assertThat(balance.getUnconfirmed(), is(TxoValue.zero()));
        assertThat(balance.getUnmatured(), is(TxoValue.zero()));
        assertThat(balance.getLightning(), is(TxoValue.zero()));
        assertThat(balance.getTotal(), is(TxoValue.of(1L)));
    }

    @Test
    void itShouldSumUpValues() {
        Balance balance = Balance.builder()
                .confirmed(TxoValue.of(1L))
                .unconfirmed(TxoValue.of(20L))
                .unmatured(TxoValue.of(300L))
                .lightning(TxoValue.of(4_000L))
                .build();

        assertThat(balance.getSpendable(), is(TxoValue.of(21L)));
        assertThat(balance.getTotalOnChain(), is(TxoValue.of(321L)));
        assertThat(balance.getTotal(), is(TxoValue.of(4_321L)));
        assertThat(balance.toString(), containsString("lightning=4000"));
    }

    @Test
    void itShouldEqualZeroIfCreatedFromEmptyAddressBalance() {
        AddressBalanceResponse response = AddressBalanceResponse.builder()
                .confirmed("0")
                .unconfirmed("0.00000000")
                .build();

        assertThat(Balance.from(response), is(Balance.zero()));
    }
}
