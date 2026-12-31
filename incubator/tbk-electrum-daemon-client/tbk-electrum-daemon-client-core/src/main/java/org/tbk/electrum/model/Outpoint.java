package org.tbk.electrum.model;

import lombok.NonNull;
import lombok.Value;

import static java.util.Objects.requireNonNull;

/**
 * A reference to a transaction output, e.g. a coin of a wallet.
 */
@Value
public final class Outpoint {
    public static Outpoint of(String txid, int index) {
        return new Outpoint(txid, index);
    }

    @NonNull
    String txid;

    int index;

    private Outpoint(String txid, int index) {
        if (index < 0) {
            throw new IllegalArgumentException("'index' must not be negative");
        }
        this.txid = requireNonNull(txid, "'txid' must not be null");
        this.index = index;
    }

    /**
     * Format used by electrum: {@code <txid>:<index>}.
     */
    @Override
    public String toString() {
        return txid + ":" + index;
    }
}
