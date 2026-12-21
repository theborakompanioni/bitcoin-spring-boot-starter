package org.tbk.electrum;

import org.tbk.electrum.model.*;

import org.jspecify.annotations.Nullable;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A client for the electrum daemon. Use {@link #wallet(String)} to access a wallet.
 *
 * <p>Implementations are thread-safe. Errors are reported as {@link ElectrumException}.
 */
public interface ElectrumDaemon extends AutoCloseable {

    // ----------- daemon

    DaemonInfo getInfo();

    default boolean isConnected() {
        return getInfo().isConnected();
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

    /**
     * A handle to the wallet at the given path. Does not load the wallet.
     */
    default ElectrumWallet wallet(String walletPath) {
        return wallet(walletPath, null);
    }

    /**
     * A handle to the wallet at the given path, using the password where electrum needs it.
     * Does not load the wallet.
     */
    ElectrumWallet wallet(String walletPath, @Nullable String password);

    default ElectrumWallet wallet(WalletParams params) {
        return wallet(params.getWalletPath(), params.getPassword().orElse(null));
    }

    default Seed createMnemonicSeed() {
        return createMnemonicSeed(MakeSeedParams.builder().build());
    }

    Seed createMnemonicSeed(MakeSeedParams params);

    Wallet createWallet(CreateParams params);

    /**
     * Restore a wallet from a seed, master key or addresses.
     *
     * @return the path of the restored wallet
     */
    String restoreWallet(RestoreParams params);

    List<OpenWallet> listOpenWallets();

    // ----------- addresses

    boolean isValidAddress(String address);

    Balance getAddressBalance(String address);

    Utxos getUtxosByAddress(String address);

    List<TxHashAndBlockHeight> getAddressHistory(String address);

    boolean addAddressChangedNotificationCallback(String address, URI url);

    boolean removeAddressChangedNotificationCallback(String address);

    // ----------- transactions

    Tx getDeserializedTransaction(RawTx rawTx);

    /**
     * Broadcast a transaction to the network.
     *
     * @return the transaction id
     */
    String broadcast(RawTx rawTx);

    // ----------- messages

    String encryptMessage(String publicKeyHex, String plaintext);

    boolean verifyMessage(String address, String signature, String message);

    @Override
    void close();
}
