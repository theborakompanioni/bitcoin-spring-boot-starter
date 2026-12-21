package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Singular;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * An on-chain payment request of a wallet.
 */
@Value
@Builder
public class PaymentRequest {
    @NonNull
    String id;

    @NonNull
    String address;

    /**
     * A BIP21 uri, e.g. {@code bitcoin:bcrt1q...?amount=0.00021}.
     */
    @Nullable
    String uri;

    /**
     * The requested amount, or {@code null} for any amount.
     */
    @Nullable
    TxoValue amount;

    @NonNull
    String message;

    @NonNull
    Instant timestamp;

    /**
     * How long the request is valid, or {@link Duration#ZERO} if it never expires.
     */
    @NonNull
    Duration expiry;

    /**
     * Status code as reported by electrum, e.g. {@code 0} (unpaid), {@code 3} (paid).
     */
    int status;

    @NonNull
    String statusMessage;

    /**
     * Transactions paying to the request.
     */
    @Singular("addTxid")
    List<String> txids;

    public Optional<String> getUri() {
        return Optional.ofNullable(uri);
    }

    public Optional<TxoValue> getAmount() {
        return Optional.ofNullable(amount);
    }
}
