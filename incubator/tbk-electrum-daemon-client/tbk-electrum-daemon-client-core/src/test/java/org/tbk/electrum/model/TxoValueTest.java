package org.tbk.electrum.model;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

class TxoValueTest {

    @Test
    void zero() {
        TxoValue zero = TxoValue.zero();
        assertThat(zero.getValue(), is(0L));
        assertThat(zero.isZero(), is(true));

        TxoValue zero2 = TxoValue.of(0L);
        assertThat(zero2.getValue(), is(0L));
        assertThat(zero2.isZero(), is(true));
        assertThat(zero2, is(zero));
    }

    @Test
    void canHavePositiveValue() {
        long value = Math.abs(new SecureRandom().nextLong() + 1L);

        TxoValue txValue = TxoValue.of(value);
        assertThat(txValue.getValue(), is(greaterThanOrEqualTo(1L)));
        assertThat(txValue.isZero(), is(false));
    }

    @Test
    void canHaveNegativeValue() {
        long value = -1L * Math.abs(new SecureRandom().nextLong() + 1L);

        TxoValue txValue = TxoValue.of(value);
        assertThat(txValue.getValue(), is(lessThanOrEqualTo(-1L)));
        assertThat(txValue.isZero(), is(false));
    }

    @Test
    void toBtc() {
        TxoValue value = TxoValue.of(1337L);

        assertThat(value.isZero(), is(false));

        String valueAsBtcString = value.toBtc().toPlainString();

        assertThat(valueAsBtcString, is("0.00001337"));

        assertThat("verify equality to `ofBtc` factory method", value, is(TxoValue.ofBtc(valueAsBtcString)));
    }

    @Test
    void ofBtc() {
        TxoValue value = TxoValue.ofBtc("0.00000042");

        assertThat(value.getValue(), is(42L));
        assertThat(value.isZero(), is(false));
        String valueAsBtcString = value.toBtc().toPlainString();

        assertThat(valueAsBtcString, is("0.00000042"));

        assertThat("verify equality to `toBtc` factory method", value, is(TxoValue.of(42L)));
    }

    @Test
    void ofBtcWithTrailingDot() {
        TxoValue value = TxoValue.ofBtc("0.");

        assertThat(value, is(TxoValue.zero()));
        assertThat(value.getValue(), is(0L));
        assertThat(value.isZero(), is(true));
        String valueAsBtcString = value.toBtc().toPlainString();

        assertThat(valueAsBtcString, is("0.00000000"));
    }
}
