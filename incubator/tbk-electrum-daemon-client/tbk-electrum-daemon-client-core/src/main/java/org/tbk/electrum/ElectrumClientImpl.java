package org.tbk.electrum;

import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.*;
import tools.jackson.core.type.TypeReference;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import static java.util.Objects.requireNonNull;

class ElectrumClientImpl implements ElectrumClient {
    private static final Duration POLL_INTERVAL = Duration.ofMillis(100);

    private final JsonRpcClient rpc;

    ElectrumClientImpl(JsonRpcClient rpc) {
        this.rpc = requireNonNull(rpc);
    }

    // ----------- daemon

    @Override
    public GetInfoResponse getInfo() {
        return callNonNull("getinfo", params(), GetInfoResponse.class);
    }

    @Override
    public boolean awaitServerConnection(Duration timeout) {
        return poll(this::isConnected, timeout);
    }

    @Override
    public Version daemonVersion() {
        return Version.from(callNonNull("version", params(), String.class));
    }

    @Override
    public Map<String, String> daemonVersionInfo() {
        return callNonNull("version_info", params(), new TypeReference<>() {
        });
    }

    @Override
    public Feerate getFeerate() {
        return Feerate.from(callNonNull("getfeerate", params(), GetFeerateResponse.class));
    }

    // ----------- config

    @Override
    public List<String> listConfigKeys() {
        return callNonNull("listconfig", params(), new TypeReference<>() {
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
    public Seed createMnemonicSeed(MakeSeedParams params) {
        return Seed.fromPhrase(callNonNull("make_seed", params(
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

        return Wallet.from(callNonNull("create", params(
                "passphrase", params.getPassphrase(),
                "encrypt_file", params.getEncryptFile(),
                "seed_type", params.getSeedType(),
                "password", params.getPassword(),
                "wallet_path", params.getWalletPath()
        ), CreateResponse.class));
    }

    @Override
    public RestoreResponse restoreWallet(RestoreParams params) {
        return callNonNull("restore", params(
                "text", params.getText(),
                "passphrase", params.getPassphrase(),
                "encrypt_file", params.getEncryptFile(),
                "password", params.getPassword(),
                "wallet_path", params.getWalletPath()
        ), RestoreResponse.class);
    }

    @Override
    public List<ListWalletEntry> listOpenWallets() {
        return callNonNull("list_wallets", params(), new TypeReference<>() {
        });
    }

    @Override
    public void loadWallet(@Nullable String walletPath, @Nullable String password) {
        rpc.call("load_wallet", params("wallet_path", walletPath, "password", password));
    }

    @Override
    public void unlockWallet(@Nullable String walletPath, @Nullable String password) {
        rpc.call("unlock", params("wallet_path", walletPath, "password", password));
    }

    @Override
    public boolean closeWallet(@Nullable String walletPath) {
        return callNonNull("close_wallet", params("wallet_path", walletPath), Boolean.class);
    }

    @Override
    public Seed getMnemonicSeed(@Nullable String walletPath, @Nullable String password) {
        String result = rpc.call("getseed", params("password", password, "wallet_path", walletPath), String.class);

        boolean seedIsAbsent = result == null || result.isEmpty();
        if (seedIsAbsent) {
            throw new IllegalStateException("Seed has not been returned by electrum - "
                                            + "maybe you have loaded a watchonly wallet?");
        }

        return Seed.fromPhrase(result);
    }

    @Override
    public boolean isWalletSynchronized(@Nullable String walletPath) {
        return callNonNull("is_synchronized", params("wallet_path", walletPath), Boolean.class);
    }

    @Override
    public boolean awaitWalletSynchronization(@Nullable String walletPath, Duration timeout) {
        return poll(() -> isWalletSynchronized(walletPath), timeout);
    }

    // ----------- addresses

    @Override
    public List<String> listAddresses(ListAddressParams params) {
        return callNonNull("listaddresses", listAddressParams(params, false), new TypeReference<>() {
        });
    }

    @Override
    public List<AddressWithBalance> listAddressesWithBalance(ListAddressParams params) {
        List<List<String>> result = callNonNull("listaddresses", listAddressParams(params, true), new TypeReference<>() {
        });

        return result.stream()
                .filter(it -> it.size() >= 2)
                .map(AddressWithBalance::from)
                .toList();
    }

    private static Map<String, Object> listAddressParams(ListAddressParams params, boolean withBalanceAndLabels) {
        Map<String, Object> result = params(
                "receiving", params.getReceiving(),
                "change", params.getChange(),
                "frozen", params.getFrozen(),
                "unused", params.getUnused(),
                "funded", params.getFunded(),
                "wallet_path", params.getWalletPath()
        );
        if (withBalanceAndLabels) {
            result.put("balance", true);
            result.put("labels", true);
        }
        return result;
    }

    @Override
    public Optional<String> getUnusedAddress(@Nullable String walletPath) {
        return Optional.ofNullable(rpc.call("getunusedaddress", params("wallet_path", walletPath), String.class));
    }

    @Override
    public String createNewAddress(@Nullable String walletPath) {
        return callNonNull("createnewaddress", params("wallet_path", walletPath), String.class);
    }

    @Override
    public boolean isOwnerOfAddress(String address, @Nullable String walletPath) {
        return callNonNull("ismine", params("address", address, "wallet_path", walletPath), Boolean.class);
    }

    @Override
    public boolean isValidAddress(String address) {
        return callNonNull("validateaddress", params("address", address), Boolean.class);
    }

    @Override
    public List<String> getPublicKeys(String address, @Nullable String walletPath) {
        return callNonNull("getpubkeys", params("address", address, "wallet_path", walletPath), new TypeReference<>() {
        });
    }

    @Override
    public void setLabel(String key, String label, @Nullable String walletPath) {
        rpc.call("setlabel", params("key", key, "label", label, "wallet_path", walletPath));
    }

    @Override
    public boolean changeGapLimit(int gapLimit, @Nullable String walletPath) {
        return callNonNull("changegaplimit", params(
                "new_limit", gapLimit,
                "iknowwhatimdoing", true,
                "wallet_path", walletPath
        ), Boolean.class);
    }

    @Override
    public boolean freezeAddress(String address, @Nullable String walletPath) {
        return callNonNull("freeze", params("address", address, "wallet_path", walletPath), Boolean.class);
    }

    @Override
    public boolean unfreezeAddress(String address, @Nullable String walletPath) {
        return callNonNull("unfreeze", params("address", address, "wallet_path", walletPath), Boolean.class);
    }

    @Override
    public boolean freezeCoin(Outpoint coin, @Nullable String walletPath) {
        return callNonNull("freeze_utxo", params("coin", coin.toString(), "wallet_path", walletPath), Boolean.class);
    }

    @Override
    public boolean unfreezeCoin(Outpoint coin, @Nullable String walletPath) {
        return callNonNull("unfreeze_utxo", params("coin", coin.toString(), "wallet_path", walletPath), Boolean.class);
    }

    @Override
    public int getMinAcceptableGap(@Nullable String walletPath) {
        return callNonNull("getminacceptablegap", params("wallet_path", walletPath), Integer.class);
    }

    @Override
    public boolean addAddressChangedNotificationCallback(String address, URI url) {
        return callNonNull("notify", params("address", address, "URL", url.toString()), Boolean.class);
    }

    @Override
    public boolean removeAddressChangedNotificationCallback(String address) {
        String emptyUrlToRemoveAddressCallback = "";
        return callNonNull("notify", params("address", address, "URL", emptyUrlToRemoveAddressCallback), Boolean.class);
    }

    // ----------- balances and history

    @Override
    public Balance getBalance(@Nullable String walletPath) {
        return Balance.from(callNonNull("getbalance", params("wallet_path", walletPath), BalanceResponse.class));
    }

    @Override
    public Balance getAddressBalance(String address) {
        return Balance.from(callNonNull("getaddressbalance", params("address", address), AddressBalanceResponse.class));
    }

    @Override
    public Utxos getUtxos(@Nullable String walletPath) {
        return Utxos.fromUnspent(callNonNull("listunspent", params("wallet_path", walletPath), new TypeReference<>() {
        }));
    }

    @Override
    public Utxos getUtxosByAddress(String address) {
        return Utxos.fromAddressUnspent(address, callNonNull("getaddressunspent", params("address", address), new TypeReference<>() {
        }));
    }

    @Override
    public List<TxHashAndBlockHeight> getAddressHistory(String address) {
        List<AddressHistoryResponse.Entry> result = callNonNull("getaddresshistory", params("address", address), new TypeReference<>() {
        });
        return result.stream()
                .map(TxHashAndBlockHeight::from)
                .toList();
    }

    @Override
    public OnchainHistory getOnchainHistory(OnchainHistoryParams params) {
        return OnchainHistory.from(callNonNull("onchain_history", params(
                "show_addresses", true,
                "year", params.getYear(),
                "show_fiat", false,
                "from_height", params.getFromHeight(),
                "to_height", params.getToHeight(),
                "wallet_path", params.getWalletPath()
        ), new TypeReference<>() {
        }));
    }

    @Override
    public OnchainSummary getOnchainCapitalGains(OnchainCapitalGainsParams params) {
        return OnchainSummary.from(callNonNull("onchain_capital_gains", params(
                "year", params.getYear(),
                "wallet_path", params.getWalletPath()
        ), OnchainCapitalGainsResponse.class));
    }

    @Override
    public AddRequestResponse addRequest(AddRequestParams params) {
        return callNonNull("add_request", params(
                "amount", params.getAmount().toBtc().toPlainString(),
                "memo", params.getMemo(),
                "expiry", Optional.ofNullable(params.getExpiry()).map(Duration::toSeconds).orElse(null),
                "force", params.getForce(),
                "wallet_path", params.getWalletPath()
        ), AddRequestResponse.class);
    }

    // ----------- transactions

    @Override
    public RawTx getRawTransaction(String txid, @Nullable String walletPath) {
        return RawTx.fromHexOrBase64(callNonNull("gettransaction", params("txid", txid, "wallet_path", walletPath), String.class));
    }

    @Override
    public Tx getDeserializedTransaction(RawTx rawTx) {
        return Tx.from(callNonNull("deserialize", params("tx", rawTx.getHex()), DeserializeResponse.class));
    }

    @Override
    public RawTx createTransaction(Payment payment, @Nullable String walletPath, @Nullable String password) {
        return payto(payment, false, walletPath, password);
    }

    @Override
    public RawTx createUnsignedTransaction(Payment payment, @Nullable String walletPath, @Nullable String password) {
        return payto(payment, true, walletPath, password);
    }

    private RawTx payto(Payment payment, boolean unsigned, @Nullable String walletPath, @Nullable String password) {
        return RawTx.fromHexOrBase64(callNonNull("payto", params(
                "destination", payment.getDestination(),
                "amount", payment.getAmount().map(it -> it.toBtc().toPlainString()).orElse("!"),
                "fee", payment.getFee().map(it -> it.toBtc().toPlainString()).orElse(null),
                // electrum expects sat/vB and converts it back to sat/kvB
                "feerate", payment.getFeeRate().map(it -> BigDecimal.valueOf(it, 3).toPlainString()).orElse(null),
                "from_addr", payment.getFromAddress().orElse(null),
                "from_coins", payment.getFromCoins().isEmpty() ? null : payment.getFromCoins().stream()
                        .map(Outpoint::toString)
                        .collect(Collectors.joining(",")),
                "change_addr", payment.getChangeAddress().orElse(null),
                "unsigned", unsigned,
                "rbf", payment.isReplaceByFee(),
                "locktime", payment.getLocktime().orElse(null),
                "addtransaction", payment.isAddTransaction(),
                "password", password,
                "wallet_path", walletPath
        ), String.class));
    }

    @Override
    public RawTx signTransaction(RawTx tx, @Nullable String walletPath, @Nullable String password) {
        RawTx result = RawTx.fromHexOrBase64(callNonNull("signtransaction", params(
                "tx", tx.getHex(),
                "password", password,
                "wallet_path", walletPath
        ), String.class));
        boolean rawTxHasNotChanged = tx.getHex().equals(result.getHex());
        if (rawTxHasNotChanged) {
            throw new IllegalStateException("Transaction has not been signed by electrum - "
                                            + "maybe you have loaded a watchonly wallet?");
        }

        return result;
    }

    @Override
    public String broadcast(RawTx rawTx) {
        return callNonNull("broadcast", params("tx", rawTx.getHex()), String.class);
    }

    // ----------- messages

    @Override
    public String encryptMessage(String publicKeyHex, String plaintext) {
        return callNonNull("encrypt", params("pubkey", publicKeyHex, "message", plaintext), String.class);
    }

    @Override
    public String decryptMessage(String publicKeyHex, String encryptedMessage, @Nullable String walletPath, @Nullable String password) {
        return callNonNull("decrypt", params(
                "pubkey", publicKeyHex,
                "encrypted", encryptedMessage,
                "password", password,
                "wallet_path", walletPath
        ), String.class);
    }

    @Override
    public String signMessage(String address, String message, @Nullable String walletPath, @Nullable String password) {
        return callNonNull("signmessage", params(
                "address", address,
                "message", message,
                "password", password,
                "wallet_path", walletPath
        ), String.class);
    }

    @Override
    public boolean verifyMessage(String address, String signature, String message) {
        return callNonNull("verifymessage", params(
                "address", address,
                "signature", signature,
                "message", message
        ), Boolean.class);
    }

    @Override
    public void close() {
        rpc.close();
    }

    private <T> T callNonNull(String method, Map<String, ?> params, Class<T> resultType) {
        return requireResult(method, rpc.call(method, params, resultType));
    }

    private <T> T callNonNull(String method, Map<String, ?> params, TypeReference<T> resultType) {
        return requireResult(method, rpc.call(method, params, resultType));
    }

    private static <T> T requireResult(String method, @Nullable T result) {
        if (result == null) {
            throw new ElectrumException("Missing result for '%s'".formatted(method));
        }
        return result;
    }

    /**
     * Named params without {@code null} values, so that the daemon applies its defaults.
     */
    private static Map<String, Object> params(Object... keyValues) {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            if (keyValues[i + 1] != null) {
                params.put((String) keyValues[i], keyValues[i + 1]);
            }
        }
        return params;
    }

    private static boolean poll(BooleanSupplier condition, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() - deadline >= 0) {
                return false;
            }
            try {
                Thread.sleep(POLL_INTERVAL);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ElectrumException("Interrupted while waiting", e);
            }
        }
        return true;
    }
}
