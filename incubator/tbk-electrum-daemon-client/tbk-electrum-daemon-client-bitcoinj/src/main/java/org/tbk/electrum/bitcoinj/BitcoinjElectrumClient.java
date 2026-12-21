package org.tbk.electrum.bitcoinj;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.core.NetworkParameters;
import org.bitcoinj.core.Transaction;
import org.bitcoinj.crypto.ECKey;
import org.tbk.electrum.ElectrumClient;
import org.tbk.electrum.bitcoinj.model.BitcoinjBalance;
import org.tbk.electrum.bitcoinj.model.BitcoinjUtxos;
import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.RawTx;

import javax.annotation.Nullable;
import java.net.URI;
import java.nio.ByteBuffer;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static java.util.Objects.requireNonNull;

/**
 * An electrum client using bitcoinj types.
 *
 * <p>A {@code walletPath} of {@code null} refers to the wallet loaded last that is still open
 * (or {@code default_wallet} if there is none). Pass the path explicitly if multiple wallets are open.
 */
public class BitcoinjElectrumClient {

    private final NetworkParameters network;
    private final ElectrumClient delegate;

    public BitcoinjElectrumClient(NetworkParameters network, ElectrumClient delegate) {
        this.network = requireNonNull(network);
        this.delegate = requireNonNull(delegate);
    }

    public ElectrumClient delegate() {
        return delegate;
    }

    public BitcoinjBalance getBalance(@Nullable String walletPath) {
        return BitcoinjBalance.from(delegate.getBalance(walletPath));
    }

    public BitcoinjBalance getAddressBalance(Address address) {
        return BitcoinjBalance.from(delegate.getAddressBalance(address.toString()));
    }

    public BitcoinjUtxos getUtxosByAddress(Address address) {
        return BitcoinjUtxos.from(delegate.getUtxosByAddress(address.toString()));
    }

    public List<Address> listAddresses(ListAddressParams params) {
        return delegate.listAddresses(params).stream()
                .map(this::toAddress)
                .toList();
    }

    public Optional<Address> getUnusedAddress(@Nullable String walletPath) {
        return delegate.getUnusedAddress(walletPath).map(this::toAddress);
    }

    public Address createNewAddress(@Nullable String walletPath) {
        return toAddress(delegate.createNewAddress(walletPath));
    }

    public boolean isOwnerOfAddress(Address address, @Nullable String walletPath) {
        return delegate.isOwnerOfAddress(address.toString(), walletPath);
    }

    public List<ECKey> getPublicKeys(Address address, @Nullable String walletPath) {
        return delegate.getPublicKeys(address.toString(), walletPath).stream()
                .map(it -> ECKey.fromPublicOnly(HexFormat.of().parseHex(it)))
                .toList();
    }

    public Transaction getTransaction(Sha256Hash txid, @Nullable String walletPath) {
        RawTx rawTx = delegate.getRawTransaction(txid.toString(), walletPath);
        return Transaction.read(ByteBuffer.wrap(HexFormat.of().parseHex(rawTx.getHex())));
    }

    public boolean addAddressChangedNotificationCallback(Address address, URI url) {
        return delegate.addAddressChangedNotificationCallback(address.toString(), url);
    }

    private Address toAddress(String address) {
        return Address.fromString(this.network, address);
    }
}
