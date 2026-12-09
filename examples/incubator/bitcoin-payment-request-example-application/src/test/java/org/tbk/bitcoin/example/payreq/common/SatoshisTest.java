package org.tbk.bitcoin.example.payreq.common;

import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SatoshisTest {

    @Test
    void itShouldConvertBitcoinToSatoshis() {
        // amounts with trailing zeros must not lose their scale
        assertThat(Satoshis.fromBitcoin(Money.of(BigDecimal.ONE, "BTC")), is(100_000_000L));
        assertThat(Satoshis.fromBitcoin(Money.of(new BigDecimal("0.001"), "BTC")), is(100_000L));
        assertThat(Satoshis.fromBitcoin(Money.of(new BigDecimal("0.0001234"), "BTC")), is(12_340L));
        assertThat(Satoshis.fromBitcoin(Money.of(new BigDecimal("0.00000001"), "BTC")), is(1L));
        assertThat(Satoshis.fromBitcoin(Money.of(new BigDecimal("21000000"), "BTC")), is(2_100_000_000_000_000L));
        assertThat(Satoshis.fromBitcoin(Money.of(BigDecimal.ZERO, "BTC")), is(0L));
        assertThat(Satoshis.fromBitcoin(Money.ofMinor(Currencies.BTC, 42)), is(42L));
    }

    @Test
    void itShouldRejectFractionalSatoshis() {
        assertThrows(ArithmeticException.class, () -> Satoshis.fromBitcoin(Money.of(new BigDecimal("0.000000001"), "BTC")));
    }

    @Test
    void itShouldRejectOtherCurrencies() {
        assertThrows(IllegalArgumentException.class, () -> Satoshis.fromBitcoin(Money.of(BigDecimal.ONE, "EUR")));
    }
}
