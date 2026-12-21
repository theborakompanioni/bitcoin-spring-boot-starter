package org.tbk.electrum;

import org.tbk.electrum.model.*;
import tools.jackson.core.type.TypeReference;

import org.jspecify.annotations.Nullable;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.util.Objects.requireNonNull;
import static org.tbk.electrum.JsonRpcClient.params;
import static org.tbk.electrum.JsonRpcClient.poll;
import static org.tbk.electrum.ResponseMapper.*;

final class ElectrumDaemonImpl implements ElectrumDaemon {

    private final JsonRpcClient rpc;

    ElectrumDaemonImpl(JsonRpcClient rpc) {
        this.rpc = requireNonNull(rpc);
    }

    // ----------- daemon

    @Override
    public DaemonInfo getInfo() {
        return toDaemonInfo(rpc.callNonNull("getinfo", params(), GetInfoResponse.class));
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
        return toFeerate(rpc.callNonNull("getfeerate", params(), GetFeerateResponse.class));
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

        return toWallet(rpc.callNonNull("create", params(
                "passphrase", params.getPassphrase(),
                "encrypt_file", params.getEncryptFile(),
                "seed_type", params.getSeedType(),
                "password", params.getPassword(),
                "wallet_path", params.getWalletPath()
        ), CreateResponse.class));
    }

    @Override
    public String restoreWallet(RestoreParams params) {
        return rpc.callNonNull("restore", params(
                "text", params.getText(),
                "passphrase", params.getPassphrase(),
                "encrypt_file", params.getEncryptFile(),
                "password", params.getPassword(),
                "wallet_path", params.getWalletPath()
        ), RestoreResponse.class).getPath();
    }

    @Override
    public List<OpenWallet> listOpenWallets() {
        List<ListWalletEntry> result = rpc.callNonNull("list_wallets", params(), new TypeReference<>() {
        });
        return result.stream()
                .map(ResponseMapper::toOpenWallet)
                .toList();
    }

    // ----------- addresses

    @Override
    public boolean isValidAddress(String address) {
        return rpc.callNonNull("validateaddress", params("address", address), Boolean.class);
    }

    @Override
    public Balance getAddressBalance(String address) {
        return toBalance(rpc.callNonNull("getaddressbalance", params("address", address), AddressBalanceResponse.class));
    }

    @Override
    public Utxos getUtxosByAddress(String address) {
        return toUtxos(address, rpc.callNonNull("getaddressunspent", params("address", address), new TypeReference<>() {
        }));
    }

    @Override
    public List<TxHashAndBlockHeight> getAddressHistory(String address) {
        List<AddressHistoryResponse.Entry> result = rpc.callNonNull("getaddresshistory", params("address", address), new TypeReference<>() {
        });
        return result.stream()
                .map(ResponseMapper::toTxHashAndBlockHeight)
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
        return toTx(rpc.callNonNull("deserialize", params("tx", rawTx.getHex()), DeserializeResponse.class));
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
