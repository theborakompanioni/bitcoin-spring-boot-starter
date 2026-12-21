package org.tbk.electrum.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaymentTest {

    @Test
    void itShouldHaveDefaults() {
        Payment payment = Payment.to("address", TxoValue.of(1L));

        assertThat(payment.getAmount(), is(Optional.of(TxoValue.of(1L))));
        assertThat(payment.getFee(), is(Optional.empty()));
        assertThat(payment.getFeeRate(), is(Optional.empty()));
        assertThat(payment.getFromCoins(), is(List.of()));
        assertThat(payment.isReplaceByFee(), is(true));
        assertThat(payment.isAddTransaction(), is(false));
        assertThat(Payment.allTo("address").getAmount(), is(Optional.empty()));
    }

    @Test
    void itShouldRejectInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> Payment.to("address", TxoValue.zero()));
        assertThrows(IllegalArgumentException.class, () -> Payment.allTo("address").withFeeRate(-1L));
        assertThrows(IllegalArgumentException.class, () -> Payment.allTo("address").withLocktime(-1L));
        assertThrows(IllegalArgumentException.class, () -> Payment.allTo("address").withLocktime(1L << 32));
        assertThrows(NullPointerException.class, () -> Payment.to(null, TxoValue.of(1L)));
    }

    @Test
    void itShouldRejectFeeAndFeeRate() {
        Payment withFee = Payment.allTo("address").withFee(TxoValue.of(1L));

        assertThrows(IllegalArgumentException.class, () -> withFee.withFeeRate(1_000L));
    }

    @Test
    void itShouldCopyCoins() {
        List<Outpoint> coins = new java.util.ArrayList<>(List.of(Outpoint.of("txid", 0)));
        Payment payment = Payment.allTo("address").withFromCoins(coins);
        coins.clear();

        assertThat(payment.getFromCoins(), is(List.of(Outpoint.of("txid", 0))));
    }

    @Test
    void outpointShouldUseElectrumFormat() {
        assertThat(Outpoint.of("txid", 3).toString(), is("txid:3"));
        assertThrows(IllegalArgumentException.class, () -> Outpoint.of("txid", -1));
    }
}
