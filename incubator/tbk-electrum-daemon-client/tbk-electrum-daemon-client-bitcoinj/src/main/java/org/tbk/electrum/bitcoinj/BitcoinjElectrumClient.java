package org.tbk.electrum.bitcoinj;

import org.bitcoinj.base.Address;
import org.bitcoinj.core.NetworkParameters;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.bitcoinj.model.BitcoinjBalance;
import org.tbk.electrum.bitcoinj.model.BitcoinjUtxos;
import org.tbk.electrum.model.WalletParams;

import org.jspecify.annotations.Nullable;
import java.net.URI;

import static java.util.Objects.requireNonNull;

/**
 * An electrum daemon client using bitcoinj types.
 */
public class BitcoinjElectrumClient {
    private final NetworkParameters network;
    private final ElectrumDaemon delegate;

    public BitcoinjElectrumClient(NetworkParameters network, ElectrumDaemon delegate) {
        this.network = requireNonNull(network);
        this.delegate = requireNonNull(delegate);
    }

    public ElectrumDaemon delegate() {
        return delegate;
    }

    public BitcoinjElectrumWallet wallet(String walletPath) {
        return wallet(walletPath, null);
    }

    public BitcoinjElectrumWallet wallet(String walletPath, @Nullable String password) {
        return new BitcoinjElectrumWallet(network, delegate.wallet(walletPath, password));
    }

    public BitcoinjElectrumWallet wallet(WalletParams params) {
        return new BitcoinjElectrumWallet(network, delegate.wallet(params));
    }

    public BitcoinjBalance getAddressBalance(Address address) {
        return BitcoinjBalance.from(delegate.getAddressBalance(address.toString()));
    }

    public BitcoinjUtxos getUtxosByAddress(Address address) {
        return BitcoinjUtxos.from(delegate.getUtxosByAddress(address.toString()));
    }

    public boolean addAddressChangedNotificationCallback(Address address, URI url) {
        return delegate.addAddressChangedNotificationCallback(address.toString(), url);
    }
}
