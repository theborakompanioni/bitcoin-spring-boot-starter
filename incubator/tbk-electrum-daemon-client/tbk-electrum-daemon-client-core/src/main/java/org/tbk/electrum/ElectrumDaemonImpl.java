package org.tbk.electrum;

import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.*;
import tools.jackson.core.type.TypeReference;

import javax.annotation.Nullable;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.util.Objects.requireNonNull;
import static org.tbk.electrum.JsonRpcClient.params;
import static org.tbk.electrum.JsonRpcClient.poll;

final class ElectrumDaemonImpl implements ElectrumDaemon {

    private final JsonRpcClient rpc;

    ElectrumDaemonImpl(JsonRpcClient rpc) {
        this.rpc = requireNonNull(rpc);
    }

    // ----------- daemon

    @Override
    public GetInfoResponse getInfo() {
        return rpc.callNonNull("getinfo", params(), GetInfoResponse.class);
    }

    @Override
    public boolean awaitServerConnection(Duration timeout) {
        return poll(this::isConnected, timeout);
    }

    @Override
    public Version daemonVersion() {
        return Version.from(rpc.callNonNull("version", params(), String.class));
    }

    @Override
    public Map<String, String> daemonVersionInfo() {
        return rpc.callNonNull("version_info", params(), new TypeReference<>() {
        });
    }

    @Override
    public Feerate getFeerate() {
        return Feerate.from(rpc.callNonNull("getfeerate", params(), GetFeerateResponse.class));
    }

    // ----------- config

    @Override
    public List<String> listConfigKeys() {
        return rpc.callNonNull("listconfig", params(), new TypeReference<>() {
        });
    }

    @Override
    public Optional<Object> getConfig(String key) {
        return Optional.ofNullable(rpc.call("getconfig", params("key", key), Object.class));
    }

    @Override
    public void setConfig(String key, String value) {
        rpc.call("setconfig", params("key", key, "value", value));
    }

    @Override
    public void unsetConfig(String key) {
        rpc.call("unsetconfig", params("key", key));
    }

    // ----------- wallets

    @Override
    public ElectrumWallet wallet(String walletPath, @Nullable String password) {
        return new ElectrumWalletImpl(rpc, walletPath, password);
    }

    @Override
    public Seed createMnemonicSeed(MakeSeedParams params) {
        return Seed.fromPhrase(rpc.callNonNull("make_seed", params(
                "seed_type", params.getSeedType(),
                "language", params.getLanguage(),
                "nbits", params.getNbits()
        ), String.class));
    }

    @Override
    public Wallet createWallet(CreateParams params) {
        if (Boolean.TRUE.equals(params.getEncryptFile()) && params.getPassword() == null) {
            throw new IllegalArgumentException("'password' must not be empty if encryption is enabled");
        }

        return Wallet.from(rpc.callNonNull("create", params(
                "passphrase", params.getPassphrase(),
                "encrypt_file", params.getEncryptFile(),
                "seed_type", params.getSeedType(),
                "password", params.getPassword(),
                "wallet_path", params.getWalletPath()
        ), CreateResponse.class));
    }

    @Override
    public RestoreResponse restoreWallet(RestoreParams params) {
        return rpc.callNonNull("restore", params(
                "text", params.getText(),
                "passphrase", params.getPassphrase(),
                "encrypt_file", params.getEncryptFile(),
                "password", params.getPassword(),
                "wallet_path", params.getWalletPath()
        ), RestoreResponse.class);
    }

    @Override
    public List<ListWalletEntry> listOpenWallets() {
        return rpc.callNonNull("list_wallets", params(), new TypeReference<>() {
        });
    }

    // ----------- addresses

    @Override
    public boolean isValidAddress(String address) {
        return rpc.callNonNull("validateaddress", params("address", address), Boolean.class);
    }

    @Override
    public Balance getAddressBalance(String address) {
        return Balance.from(rpc.callNonNull("getaddressbalance", params("address", address), AddressBalanceResponse.class));
    }

    @Override
    public Utxos getUtxosByAddress(String address) {
        return Utxos.fromAddressUnspent(address, rpc.callNonNull("getaddressunspent", params("address", address), new TypeReference<>() {
        }));
    }

    @Override
    public List<TxHashAndBlockHeight> getAddressHistory(String address) {
        List<AddressHistoryResponse.Entry> result = rpc.callNonNull("getaddresshistory", params("address", address), new TypeReference<>() {
        });
        return result.stream()
                .map(TxHashAndBlockHeight::from)
                .toList();
    }

    @Override
    public boolean addAddressChangedNotificationCallback(String address, URI url) {
        return rpc.callNonNull("notify", params("address", address, "URL", url.toString()), Boolean.class);
    }

    @Override
    public boolean removeAddressChangedNotificationCallback(String address) {
        String emptyUrlToRemoveAddressCallback = "";
        return rpc.callNonNull("notify", params("address", address, "URL", emptyUrlToRemoveAddressCallback), Boolean.class);
    }

    // ----------- transactions

    @Override
    public Tx getDeserializedTransaction(RawTx rawTx) {
        return Tx.from(rpc.callNonNull("deserialize", params("tx", rawTx.getHex()), DeserializeResponse.class));
    }

    @Override
    public String broadcast(RawTx rawTx) {
        return rpc.callNonNull("broadcast", params("tx", rawTx.getHex()), String.class);
    }

    // ----------- messages

    @Override
    public String encryptMessage(String publicKeyHex, String plaintext) {
        return rpc.callNonNull("encrypt", params("pubkey", publicKeyHex, "message", plaintext), String.class);
    }

    @Override
    public boolean verifyMessage(String address, String signature, String message) {
        return rpc.callNonNull("verifymessage", params(
                "address", address,
                "signature", signature,
                "message", message
        ), Boolean.class);
    }

    @Override
    public void close() {
        rpc.close();
    }
}
