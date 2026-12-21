package org.tbk.electrum.gateway.example.watch;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.bitcoinj.base.Coin;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.ElectrumWallet;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.model.OnchainSummary;
import org.tbk.electrum.model.RawTx;
import org.tbk.electrum.model.TxoValue;
import org.tbk.electrum.model.Payment;

import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import static java.util.Objects.requireNonNull;

@Slf4j
public class ElectrumDaemonWalletSendBalance implements Callable<Boolean> {
    @Value
    @Builder
    public static class Options {
        @NonNull
        WalletParams walletParams;

        /**
         * @param destinationAddress the destination address
         * @return the destination address
         */
        @NonNull
        String destinationAddress;
    }

    private final ElectrumDaemon client;
    private final Options options;

    private final AtomicReference<TxoValue> incoming = new AtomicReference<>();

    public ElectrumDaemonWalletSendBalance(ElectrumDaemon client, Options options) {
        this.client = requireNonNull(client);
        this.options = requireNonNull(options);
    }

    @Override
    public Boolean call() {
        try {
            return callInner();
        } catch (Exception e) {
            log.error("Error during callInner", e);
            return false;
        }
    }

    private Boolean callInner() {
        ElectrumWallet wallet = client.wallet(options.getWalletParams());

        log.debug("Run ElectrumDaemonWalletSendBalance for {}..", wallet.getPath());

        OnchainSummary summary = wallet.getOnchainCapitalGains();

        log.debug("Wallet summary: {}", summary);

        TxoValue currentIncoming = summary.getIncoming();
        TxoValue previousIncoming = this.incoming.get();
        if (previousIncoming == null) {
            this.incoming.set(currentIncoming);
            return false;
        }

        boolean incomingValueStayedTheSame = previousIncoming.equals(currentIncoming);
        if (incomingValueStayedTheSame) {
            return false;
        }

        log.info("found end balance: {}", Coin.valueOf(summary.getEndBalance().getValue()).toFriendlyString());

        RawTx unsignedTransaction = wallet.createUnsignedTransaction(Payment.allTo(options.getDestinationAddress()));

        RawTx rawTx = wallet.signTransaction(unsignedTransaction);

        log.info("rawTx (signed): {}", rawTx);

        String broadcast = client.broadcast(rawTx);

        log.info("broadcast: {}", broadcast);

        // only remember the value after a successful broadcast - a failed attempt will be retried on the next run
        this.incoming.set(currentIncoming);

        return true;
    }
}
