package org.tbk.electrum.model;

import lombok.NonNull;
import lombok.Value;
import lombok.With;

import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.Optional;

import static java.util.Objects.requireNonNull;

/**
 * An on-chain payment to a single address.
 *
 * <p>Without fee or fee rate, the daemon applies its configured fee policy.
 */
@Value
public final class Payment {

    public static Payment to(String address, TxoValue amount) {
        return new Payment(address, amount, null, null, null, null, List.of(), null, true, false);
    }

    /**
     * Send all spendable coins (or all selected coins) to the address.
     */
    public static Payment allTo(String address) {
        return new Payment(address, null, null, null, null, null, List.of(), null, true, false);
    }

    @NonNull
    String destination;

    /**
     * The amount to send or {@code null} to send the maximum available.
     */
    @Nullable
    TxoValue amount;

    @With
    @Nullable
    TxoValue fee;

    /**
     * The fee rate in sat/kvB (as reported by {@link Feerate#getSatPerKvbyte()}).
     */
    @With
    @Nullable
    Long feeRate;

    @With
    @Nullable
    String changeAddress;

    /**
     * Spend only coins of this wallet address.
     */
    @With
    @Nullable
    String fromAddress;

    /**
     * Spend only these coins of the wallet.
     */
    @With
    @NonNull
    List<Outpoint> fromCoins;

    @With
    @Nullable
    Long locktime;

    /**
     * Whether to signal opt-in replace-by-fee (default: {@code true}).
     */
    @With
    boolean replaceByFee;

    /**
     * Whether to add the transaction to the wallet history before broadcasting it (default: {@code false}).
     */
    @With
    boolean addTransaction;

    private Payment(String destination,
                    @Nullable TxoValue amount,
                    @Nullable TxoValue fee,
                    @Nullable Long feeRate,
                    @Nullable String changeAddress,
                    @Nullable String fromAddress,
                    List<Outpoint> fromCoins,
                    @Nullable Long locktime,
                    boolean replaceByFee,
                    boolean addTransaction) {
        if (amount != null && amount.getValue() <= 0L) {
            throw new IllegalArgumentException("'amount' must be positive");
        }
        if (fee != null && fee.getValue() < 0L) {
            throw new IllegalArgumentException("'fee' must not be negative");
        }
        if (feeRate != null && feeRate < 0L) {
            throw new IllegalArgumentException("'feeRate' must not be negative");
        }
        if (fee != null && feeRate != null) {
            throw new IllegalArgumentException("Only one of 'fee' and 'feeRate' can be set");
        }
        if (locktime != null && (locktime < 0L || locktime > 0xFFFFFFFFL)) {
            throw new IllegalArgumentException("'locktime' must be an unsigned 32 bit integer");
        }
        this.destination = requireNonNull(destination, "'destination' must not be null");
        this.amount = amount;
        this.fee = fee;
        this.feeRate = feeRate;
        this.changeAddress = changeAddress;
        this.fromAddress = fromAddress;
        this.fromCoins = List.copyOf(fromCoins);
        this.locktime = locktime;
        this.replaceByFee = replaceByFee;
        this.addTransaction = addTransaction;
    }

    public Optional<TxoValue> getAmount() {
        return Optional.ofNullable(amount);
    }

    public Optional<TxoValue> getFee() {
        return Optional.ofNullable(fee);
    }

    public Optional<Long> getFeeRate() {
        return Optional.ofNullable(feeRate);
    }

    public Optional<String> getChangeAddress() {
        return Optional.ofNullable(changeAddress);
    }

    public Optional<String> getFromAddress() {
        return Optional.ofNullable(fromAddress);
    }

    public Optional<Long> getLocktime() {
        return Optional.ofNullable(locktime);
    }
}
