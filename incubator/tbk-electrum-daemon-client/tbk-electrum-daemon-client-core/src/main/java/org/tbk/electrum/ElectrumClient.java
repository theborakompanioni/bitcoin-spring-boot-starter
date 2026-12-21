package org.tbk.electrum;

import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.*;

import javax.annotation.Nullable;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A client for the electrum daemon.
 *
 * <p>Implementations are thread-safe. Errors are reported as {@link ElectrumException}.
 *
 * <p>A {@code walletPath} of {@code null} refers to the wallet loaded last that is still open
 * (or {@code default_wallet} if there is none). Pass the path explicitly if multiple wallets are open.
 */
public interface ElectrumClient extends AutoCloseable {

    // ----------- daemon

    GetInfoResponse getInfo();

    default boolean isConnected() {
        return this.getInfo().isConnected();
    }

    /**
     * Wait until the daemon is connected to an electrum server.
     *
     * @return {@code false} if the timeout elapsed before
     */
    boolean awaitServerConnection(Duration timeout);

    Version daemonVersion();

    Map<String, String> daemonVersionInfo();

    Feerate getFeerate();

    // ----------- config

    List<String> listConfigKeys();

    Optional<Object> getConfig(String key);

    default Optional<Object> getConfig(ConfigKey key) {
        return getConfig(key.getKey());
    }

    void setConfig(String key, String value);

    default void setConfig(ConfigKey key, String value) {
        setConfig(key.getKey(), value);
    }

    void unsetConfig(String key);

    default void unsetConfig(ConfigKey key) {
        unsetConfig(key.getKey());
    }

    // ----------- wallets

    default Seed createMnemonicSeed() {
        return createMnemonicSeed(MakeSeedParams.builder().build());
    }

    Seed createMnemonicSeed(MakeSeedParams params);

    Wallet createWallet(CreateParams params);

    RestoreResponse restoreWallet(RestoreParams params);

    List<ListWalletEntry> listOpenWallets();

    void loadWallet(@Nullable String walletPath, @Nullable String password);

    void unlockWallet(@Nullable String walletPath, @Nullable String password);

    boolean closeWallet(@Nullable String walletPath);

    /**
     * Get the seed of a wallet.
     *
     * @throws IllegalStateException if electrum did not return a seed, e.g. for watch-only wallets
     */
    Seed getMnemonicSeed(@Nullable String walletPath, @Nullable String password);

    boolean isWalletSynchronized(@Nullable String walletPath);

    /**
     * Wait until the wallet is synchronized.
     *
     * @return {@code false} if the timeout elapsed before
     */
    boolean awaitWalletSynchronization(@Nullable String walletPath, Duration timeout);

    // ----------- addresses

    List<String> listAddresses(ListAddressParams params);

    List<AddressWithBalance> listAddressesWithBalance(ListAddressParams params);

    Optional<String> getUnusedAddress(@Nullable String walletPath);

    String createNewAddress(@Nullable String walletPath);

    boolean isOwnerOfAddress(String address, @Nullable String walletPath);

    boolean isValidAddress(String address);

    List<String> getPublicKeys(String address, @Nullable String walletPath);

    void setLabel(String key, String label, @Nullable String walletPath);

    boolean changeGapLimit(int gapLimit, @Nullable String walletPath);

    /**
     * Freeze an address: its coins are not spent.
     *
     * @return {@code false} if the address is not part of the wallet
     */
    boolean freezeAddress(String address, @Nullable String walletPath);

    boolean unfreezeAddress(String address, @Nullable String walletPath);

    /**
     * Freeze a coin of the wallet: it is not spent.
     */
    boolean freezeCoin(Outpoint coin, @Nullable String walletPath);

    boolean unfreezeCoin(Outpoint coin, @Nullable String walletPath);

    int getMinAcceptableGap(@Nullable String walletPath);

    boolean addAddressChangedNotificationCallback(String address, URI url);

    boolean removeAddressChangedNotificationCallback(String address);

    // ----------- balances and history

    Balance getBalance(@Nullable String walletPath);

    Balance getAddressBalance(String address);

    Utxos getUtxos(@Nullable String walletPath);

    Utxos getUtxosByAddress(String address);

    List<TxHashAndBlockHeight> getAddressHistory(String address);

    OnchainHistory getOnchainHistory(OnchainHistoryParams params);

    OnchainSummary getOnchainCapitalGains(OnchainCapitalGainsParams params);

    AddRequestResponse addRequest(AddRequestParams params);

    // ----------- transactions

    RawTx getRawTransaction(String txid, @Nullable String walletPath);

    default Tx getDeserializedTransaction(String txid, @Nullable String walletPath) {
        return getDeserializedTransaction(getRawTransaction(txid, walletPath));
    }

    Tx getDeserializedTransaction(RawTx rawTx);

    /**
     * Create a signed transaction. Use {@link #broadcast(RawTx)} to publish it.
     */
    RawTx createTransaction(Payment payment, @Nullable String walletPath, @Nullable String password);

    /**
     * Create an unsigned transaction (psbt). Use {@link #signTransaction(RawTx, String, String)} to sign it.
     */
    RawTx createUnsignedTransaction(Payment payment, @Nullable String walletPath, @Nullable String password);

    /**
     * Sign an unsigned transaction.
     *
     * <p>Electrum does not raise an error if it cannot sign (e.g. for watch-only wallets),
     * but silently returns the unsigned transaction again.
     * The result is not complete (see {@link RawTx#isUnsigned()}) if more signatures are needed, e.g. for multisig.
     *
     * @throws IllegalStateException if electrum did not change the transaction
     */
    RawTx signTransaction(RawTx tx, @Nullable String walletPath, @Nullable String password);

    /**
     * Broadcast a transaction to the network.
     *
     * @return the transaction id
     */
    String broadcast(RawTx rawTx);

    // ----------- messages

    String encryptMessage(String publicKeyHex, String plaintext);

    String decryptMessage(String publicKeyHex, String encryptedMessage, @Nullable String walletPath, @Nullable String password);

    String signMessage(String address, String message, @Nullable String walletPath, @Nullable String password);

    boolean verifyMessage(String address, String signature, String message);

    @Override
    void close();
}
