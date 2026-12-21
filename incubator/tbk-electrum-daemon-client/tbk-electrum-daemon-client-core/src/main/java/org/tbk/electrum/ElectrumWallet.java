package org.tbk.electrum;

import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.AddRequestParams;
import org.tbk.electrum.rpc.command.AddRequestResponse;
import org.tbk.electrum.rpc.command.OnchainCapitalGainsParams;
import org.tbk.electrum.rpc.command.OnchainHistoryParams;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * A wallet of the electrum daemon, created with {@link ElectrumDaemon#wallet(String)}.
 *
 * <p>A handle without state: the wallet must be loaded with {@link #load()} before using it.
 * Implementations are thread-safe. Errors are reported as {@link ElectrumException}.
 */
public interface ElectrumWallet {

    String getPath();

    // ----------- lifecycle

    void load();

    void unlock();

    /**
     * Close the wallet in the daemon.
     */
    boolean unload();

    boolean isSynchronized();

    /**
     * Wait until the wallet is synchronized.
     *
     * @return {@code false} if the timeout elapsed before
     */
    boolean awaitSynchronization(Duration timeout);

    /**
     * Get the seed of the wallet.
     *
     * @throws IllegalStateException if electrum did not return a seed, e.g. for watch-only wallets
     */
    Seed getMnemonicSeed();

    // ----------- addresses

    default List<String> listAddresses() {
        return listAddresses(ListAddressParams.all());
    }

    List<String> listAddresses(ListAddressParams params);

    List<AddressWithBalance> listAddressesWithBalance(ListAddressParams params);

    Optional<String> getUnusedAddress();

    String createNewAddress();

    boolean isOwnerOfAddress(String address);

    List<String> getPublicKeys(String address);

    void setLabel(String key, String label);

    boolean changeGapLimit(int gapLimit);

    int getMinAcceptableGap();

    /**
     * Freeze an address: its coins are not spent.
     *
     * @return {@code false} if the address is not part of the wallet
     */
    boolean freezeAddress(String address);

    boolean unfreezeAddress(String address);

    /**
     * Freeze a coin of the wallet: it is not spent.
     */
    boolean freezeCoin(Outpoint coin);

    boolean unfreezeCoin(Outpoint coin);

    // ----------- balances and history

    Balance getBalance();

    Utxos getUtxos();

    default OnchainHistory getOnchainHistory() {
        return getOnchainHistory(OnchainHistoryParams.builder().build());
    }

    OnchainHistory getOnchainHistory(OnchainHistoryParams params);

    default OnchainSummary getOnchainCapitalGains() {
        return getOnchainCapitalGains(OnchainCapitalGainsParams.builder().build());
    }

    OnchainSummary getOnchainCapitalGains(OnchainCapitalGainsParams params);

    AddRequestResponse addRequest(AddRequestParams params);

    // ----------- transactions

    RawTx getRawTransaction(String txid);

    Tx getDeserializedTransaction(String txid);

    /**
     * Create a signed transaction. Use {@link ElectrumDaemon#broadcast(RawTx)} to publish it.
     */
    RawTx createTransaction(Payment payment);

    /**
     * Create an unsigned transaction (psbt). Use {@link #signTransaction(RawTx)} to sign it.
     */
    RawTx createUnsignedTransaction(Payment payment);

    /**
     * Sign an unsigned transaction.
     *
     * <p>Electrum does not raise an error if it cannot sign (e.g. for watch-only wallets),
     * but silently returns the unsigned transaction again.
     * The result is not complete (see {@link RawTx#isUnsigned()}) if more signatures are needed, e.g. for multisig.
     *
     * @throws IllegalStateException if electrum did not change the transaction
     */
    RawTx signTransaction(RawTx tx);

    // ----------- messages

    String decryptMessage(String publicKeyHex, String encryptedMessage);

    String signMessage(String address, String message);
}
