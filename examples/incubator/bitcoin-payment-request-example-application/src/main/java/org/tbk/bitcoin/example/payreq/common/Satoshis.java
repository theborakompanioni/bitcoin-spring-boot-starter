package org.tbk.bitcoin.example.payreq.common;

import javax.money.MonetaryAmount;
import java.math.BigDecimal;

import static com.google.common.base.Preconditions.checkArgument;

public final class Satoshis {
    private static final int BITCOIN_DECIMALS = 8;

    private Satoshis() {
        throw new UnsupportedOperationException();
    }

    /**
     * Converts a bitcoin amount to satoshis, e.g. "0.001 BTC" to 100_000.
     *
     * @param bitcoinAmount the amount in BTC
     * @return the amount in satoshis
     * @throws ArithmeticException if the amount has a fractional satoshi part or exceeds the range of long
     */
    public static long fromBitcoin(MonetaryAmount bitcoinAmount) {
        checkArgument(Currencies.BTC.equals(bitcoinAmount.getCurrency()), "Currency must be BTC");

        return bitcoinAmount.getNumber().numberValueExact(BigDecimal.class)
                .movePointRight(BITCOIN_DECIMALS)
                .longValueExact();
    }
}
