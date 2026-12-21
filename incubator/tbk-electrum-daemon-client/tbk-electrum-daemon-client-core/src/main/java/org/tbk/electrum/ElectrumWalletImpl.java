package org.tbk.electrum;

import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.*;
import tools.jackson.core.type.TypeReference;

import javax.annotation.Nullable;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static java.util.Objects.requireNonNull;
import static org.tbk.electrum.JsonRpcClient.params;
import static org.tbk.electrum.JsonRpcClient.poll;

final class ElectrumWalletImpl implements ElectrumWallet {

    private final JsonRpcClient rpc;

    private final String path;

    @Nullable
    private final String password;

    ElectrumWalletImpl(JsonRpcClient rpc, String path, @Nullable String password) {
        this.rpc = requireNonNull(rpc);
        this.path = requireNonNull(path, "'path' must not be null");
        this.password = password;
    }

    @Override
    public String getPath() {
        return path;
    }

    // ----------- lifecycle

    @Override
    public void load() {
        rpc.call("load_wallet", params("wallet_path", path, "password", password));
    }

    @Override
    public void unlock() {
        rpc.call("unlock", params("wallet_path", path, "password", password));
    }

    @Override
    public boolean unload() {
        return rpc.callNonNull("close_wallet", params("wallet_path", path), Boolean.class);
    }

    @Override
    public boolean isSynchronized() {
        return rpc.callNonNull("is_synchronized", params("wallet_path", path), Boolean.class);
    }

    @Override
    public boolean awaitSynchronization(Duration timeout) {
        return poll(this::isSynchronized, timeout);
    }

    @Override
    public Seed getMnemonicSeed() {
        String result = rpc.call("getseed", params("password", password, "wallet_path", path), String.class);

        boolean seedIsAbsent = result == null || result.isEmpty();
        if (seedIsAbsent) {
            throw new IllegalStateException("Seed has not been returned by electrum - "
                                            + "maybe you have loaded a watchonly wallet?");
        }

        return Seed.fromPhrase(result);
    }

    // ----------- addresses

    @Override
    public List<String> listAddresses(ListAddressParams params) {
        return rpc.callNonNull("listaddresses", listAddressParams(params, false), new TypeReference<>() {
        });
    }

    @Override
    public List<AddressWithBalance> listAddressesWithBalance(ListAddressParams params) {
        List<List<String>> result = rpc.callNonNull("listaddresses", listAddressParams(params, true), new TypeReference<>() {
        });

        return result.stream()
                .filter(it -> it.size() >= 2)
                .map(AddressWithBalance::from)
                .toList();
    }

    private Map<String, Object> listAddressParams(ListAddressParams params, boolean withBalanceAndLabels) {
        Map<String, Object> result = params(
                "receiving", params.getReceiving(),
                "change", params.getChange(),
                "frozen", params.getFrozen(),
                "unused", params.getUnused(),
                "funded", params.getFunded(),
                "wallet_path", path
        );
        if (withBalanceAndLabels) {
            result.put("balance", true);
            result.put("labels", true);
        }
        return result;
    }

    @Override
    public Optional<String> getUnusedAddress() {
        return Optional.ofNullable(rpc.call("getunusedaddress", params("wallet_path", path), String.class));
    }

    @Override
    public String createNewAddress() {
        return rpc.callNonNull("createnewaddress", params("wallet_path", path), String.class);
    }

    @Override
    public boolean isOwnerOfAddress(String address) {
        return rpc.callNonNull("ismine", params("address", address, "wallet_path", path), Boolean.class);
    }

    @Override
    public List<String> getPublicKeys(String address) {
        return rpc.callNonNull("getpubkeys", params("address", address, "wallet_path", path), new TypeReference<>() {
        });
    }

    @Override
    public void setLabel(String key, String label) {
        rpc.call("setlabel", params("key", key, "label", label, "wallet_path", path));
    }

    @Override
    public boolean changeGapLimit(int gapLimit) {
        return rpc.callNonNull("changegaplimit", params(
                "new_limit", gapLimit,
                "iknowwhatimdoing", true,
                "wallet_path", path
        ), Boolean.class);
    }

    @Override
    public int getMinAcceptableGap() {
        return rpc.callNonNull("getminacceptablegap", params("wallet_path", path), Integer.class);
    }

    @Override
    public boolean freezeAddress(String address) {
        return rpc.callNonNull("freeze", params("address", address, "wallet_path", path), Boolean.class);
    }

    @Override
    public boolean unfreezeAddress(String address) {
        return rpc.callNonNull("unfreeze", params("address", address, "wallet_path", path), Boolean.class);
    }

    @Override
    public boolean freezeCoin(Outpoint coin) {
        return rpc.callNonNull("freeze_utxo", params("coin", coin.toString(), "wallet_path", path), Boolean.class);
    }

    @Override
    public boolean unfreezeCoin(Outpoint coin) {
        return rpc.callNonNull("unfreeze_utxo", params("coin", coin.toString(), "wallet_path", path), Boolean.class);
    }

    // ----------- balances and history

    @Override
    public Balance getBalance() {
        return Balance.from(rpc.callNonNull("getbalance", params("wallet_path", path), BalanceResponse.class));
    }

    @Override
    public Utxos getUtxos() {
        return Utxos.fromUnspent(rpc.callNonNull("listunspent", params("wallet_path", path), new TypeReference<>() {
        }));
    }

    @Override
    public OnchainHistory getOnchainHistory(OnchainHistoryParams params) {
        return OnchainHistory.from(rpc.callNonNull("onchain_history", params(
                "show_addresses", true,
                "year", params.getYear(),
                "show_fiat", false,
                "from_height", params.getFromHeight(),
                "to_height", params.getToHeight(),
                "wallet_path", path
        ), new TypeReference<>() {
        }));
    }

    @Override
    public OnchainSummary getOnchainCapitalGains(OnchainCapitalGainsParams params) {
        return OnchainSummary.from(rpc.callNonNull("onchain_capital_gains", params(
                "year", params.getYear(),
                "wallet_path", path
        ), OnchainCapitalGainsResponse.class));
    }

    @Override
    public AddRequestResponse addRequest(AddRequestParams params) {
        return rpc.callNonNull("add_request", params(
                "amount", params.getAmount().toBtc().toPlainString(),
                "memo", params.getMemo(),
                "expiry", Optional.ofNullable(params.getExpiry()).map(Duration::toSeconds).orElse(null),
                "force", params.getForce(),
                "wallet_path", path
        ), AddRequestResponse.class);
    }

    // ----------- transactions

    @Override
    public RawTx getRawTransaction(String txid) {
        return RawTx.fromHexOrBase64(rpc.callNonNull("gettransaction", params("txid", txid, "wallet_path", path), String.class));
    }

    @Override
    public Tx getDeserializedTransaction(String txid) {
        RawTx rawTx = getRawTransaction(txid);
        return Tx.from(rpc.callNonNull("deserialize", params("tx", rawTx.getHex()), DeserializeResponse.class));
    }

    @Override
    public RawTx createTransaction(Payment payment) {
        return payto(payment, false);
    }

    @Override
    public RawTx createUnsignedTransaction(Payment payment) {
        return payto(payment, true);
    }

    private RawTx payto(Payment payment, boolean unsigned) {
        return RawTx.fromHexOrBase64(rpc.callNonNull("payto", params(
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
                "wallet_path", path
        ), String.class));
    }

    @Override
    public RawTx signTransaction(RawTx tx) {
        RawTx result = RawTx.fromHexOrBase64(rpc.callNonNull("signtransaction", params(
                "tx", tx.getHex(),
                "password", password,
                "wallet_path", path
        ), String.class));
        boolean rawTxHasNotChanged = tx.getHex().equals(result.getHex());
        if (rawTxHasNotChanged) {
            throw new IllegalStateException("Transaction has not been signed by electrum - "
                                            + "maybe you have loaded a watchonly wallet?");
        }

        return result;
    }

    // ----------- messages

    @Override
    public String decryptMessage(String publicKeyHex, String encryptedMessage) {
        return rpc.callNonNull("decrypt", params(
                "pubkey", publicKeyHex,
                "encrypted", encryptedMessage,
                "password", password,
                "wallet_path", path
        ), String.class);
    }

    @Override
    public String signMessage(String address, String message) {
        return rpc.callNonNull("signmessage", params(
                "address", address,
                "message", message,
                "password", password,
                "wallet_path", path
        ), String.class);
    }

    @Override
    public String toString() {
        return "ElectrumWallet[path=%s]".formatted(path);
    }
}
