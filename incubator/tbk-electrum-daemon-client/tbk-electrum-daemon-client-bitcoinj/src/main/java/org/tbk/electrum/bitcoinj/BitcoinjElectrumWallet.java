package org.tbk.electrum.bitcoinj;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.core.NetworkParameters;
import org.bitcoinj.core.Transaction;
import org.bitcoinj.crypto.ECKey;
import org.tbk.electrum.ElectrumWallet;
import org.tbk.electrum.bitcoinj.model.BitcoinjBalance;
import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.RawTx;

import java.nio.ByteBuffer;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static java.util.Objects.requireNonNull;

/**
 * An electrum wallet using bitcoinj types, created with {@link BitcoinjElectrumClient#wallet(String)}.
 */
public class BitcoinjElectrumWallet {
    private final NetworkParameters network;
    private final ElectrumWallet delegate;

    public BitcoinjElectrumWallet(NetworkParameters network, ElectrumWallet delegate) {
        this.network = requireNonNull(network);
        this.delegate = requireNonNull(delegate);
    }

    public ElectrumWallet delegate() {
        return delegate;
    }

    public BitcoinjBalance getBalance() {
        return BitcoinjBalance.from(delegate.getBalance());
    }

    public List<Address> listAddresses() {
        return listAddresses(ListAddressParams.all());
    }

    public List<Address> listAddresses(ListAddressParams params) {
        return delegate.listAddresses(params).stream()
                .map(this::toAddress)
                .toList();
    }

    public Optional<Address> getUnusedAddress() {
        return delegate.getUnusedAddress().map(this::toAddress);
    }

    public Address createNewAddress() {
        return toAddress(delegate.createNewAddress());
    }

    public boolean isOwnerOfAddress(Address address) {
        return delegate.isOwnerOfAddress(address.toString());
    }

    public List<ECKey> getPublicKeys(Address address) {
        return delegate.getPublicKeys(address.toString()).stream()
                .map(it -> ECKey.fromPublicOnly(HexFormat.of().parseHex(it)))
                .toList();
    }

    /**
     * Get a transaction of the wallet.
     *
     * @throws IllegalStateException if the transaction is not complete, i.e. a psbt
     */
    public Transaction getTransaction(Sha256Hash txid) {
        RawTx rawTx = delegate.getRawTransaction(txid.toString());
        if (rawTx.isUnsigned()) {
            throw new IllegalStateException("Transaction %s is not complete".formatted(txid));
        }
        return Transaction.read(ByteBuffer.wrap(HexFormat.of().parseHex(rawTx.getHex())));
    }

    private Address toAddress(String address) {
        return Address.fromString(this.network, address);
    }
}
