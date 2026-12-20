package org.tbk.electrum.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The value of a transaction output in satoshi.
 *
 * <p>This value can also be negative,
 * e.g. Electrum uses negative values for "outgoing" transactions in its "history" response.
 */
@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class TxoValue {
    private static final long ONE_BTC_IN_SATOSHI = 100_000_000L;
    private static final TxoValue ZERO = new TxoValue(0L);

    public static TxoValue zero() {
        return ZERO;
    }

    public static TxoValue of(long value) {
        return value == 0L ? ZERO : new TxoValue(value);
    }

    public static TxoValue ofBtc(String btc) {
        return TxoValue.of(new BigDecimal(btc)
                .setScale(8, RoundingMode.UNNECESSARY)
                .multiply(BigDecimal.valueOf(ONE_BTC_IN_SATOSHI))
                .longValue());
    }

    long value;

    public BigDecimal toBtc() {
        return BigDecimal.valueOf(value)
                .setScale(8, RoundingMode.UNNECESSARY)
                .divide(BigDecimal.valueOf(ONE_BTC_IN_SATOSHI), RoundingMode.UNNECESSARY);
    }

    public boolean isZero() {
        return value == 0L;
    }
}
