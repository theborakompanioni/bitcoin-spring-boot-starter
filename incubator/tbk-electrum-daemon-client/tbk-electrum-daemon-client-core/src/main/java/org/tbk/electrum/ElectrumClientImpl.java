package org.tbk.electrum;

import com.google.common.util.concurrent.ThreadFactoryBuilder;
import lombok.extern.slf4j.Slf4j;
import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.ElectrumDaemonRpcService;
import org.tbk.electrum.rpc.command.*;

import javax.annotation.Nullable;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.google.common.base.Preconditions.checkArgument;
import static com.google.common.util.concurrent.MoreExecutors.shutdownAndAwaitTermination;
import static java.util.Objects.requireNonNull;

@Slf4j
public class ElectrumClientImpl implements ElectrumClient {
    private final String serviceId = Integer.toHexString(System.identityHashCode(this));

    private final ExecutorService taskExecutor = Executors.newSingleThreadExecutor(new ThreadFactoryBuilder()
            .setNameFormat("electrum-task-" + serviceId + "-%d")
            .setDaemon(true)
            .build());

    private final ElectrumDaemonRpcService delegate;

    @Nullable
    private final AutoCloseable transportResource;

    public ElectrumClientImpl(ElectrumDaemonRpcService delegate) {
        this(delegate, null);
    }

    /**
     * Create a client.
     *
     * @param delegate          the rpc service
     * @param transportResource a resource used by the rpc service (e.g. an http client) that will be closed with this client
     */
    public ElectrumClientImpl(ElectrumDaemonRpcService delegate, @Nullable AutoCloseable transportResource) {
        this.delegate = requireNonNull(delegate);
        this.transportResource = transportResource;
    }

    // ----------- daemon

    @Override
    public GetInfoResponse getInfo() {
        return delegate.getinfo();
    }

    @Override
    public Future<?> waitForServerConnection() {
        return taskExecutor.submit(() -> {
            while (!this.isConnected()) {
                if (Thread.currentThread().isInterrupted()) {
                    return false;
                }
                try {
                    Thread.sleep(100L);
                } catch (InterruptedException e) {
                    return false;
                }
            }
            return true;
        });
    }

    @Override
    public Version daemonVersion() {
        return Version.from(delegate.version());
    }

    @Override
    public Map<String, String> daemonVersionInfo() {
        return delegate.versioninfo();
    }

    @Override
    public Feerate getFeerate() {
        return Feerate.from(delegate.getfeerate());
    }

    // ----------- config

    @Override
    public List<String> listConfigKeys() {
        return delegate.listconfig();
    }

    @Override
    public Optional<Object> getConfig(String key) {
        return Optional.ofNullable(delegate.getconfig(key));
    }

    @Override
    public void setConfig(String key, String value) {
        delegate.setconfig(key, value);
    }

    @Override
    public void unsetConfig(String key) {
        delegate.unsetconfig(key);
    }

    // ----------- wallets

    @Override
    public Seed createMnemonicSeed(MakeSeedParams params) {
        String result = delegate.makeseed(
                params.getSeedType(),
                params.getLanguage(),
                params.getNbits()
        );

        return Seed.fromPhrase(result);
    }

    @Override
    public Wallet createWallet(CreateParams params) {
        if (Boolean.TRUE.equals(params.getEncryptFile()) && params.getPassword() == null) {
            throw new IllegalArgumentException("'password' must not be empty if encryption is enabled");
        }

        return Wallet.from(delegate.create(
                params.getPassphrase(),
                params.getEncryptFile(),
                params.getSeedType(),
                params.getPassword(),
                params.getWalletPath()
        ));
    }

    @Override
    public RestoreResponse restoreWallet(RestoreParams params) {
        return delegate.restore(
                params.getText(),
                params.getPassphrase(),
                params.getEncryptFile(),
                params.getPassword(),
                params.getWalletPath()
        );
    }

    @Override
    public List<ListWalletEntry> listOpenWallets() {
        return delegate.listwallets();
    }

    @Override
    public void loadWallet(@Nullable String walletPath, @Nullable String password) {
        delegate.loadwallet(walletPath, password);
    }

    @Override
    public void unlockWallet(@Nullable String walletPath, @Nullable String password) {
        delegate.unlock(walletPath, password);
    }

    @Override
    public boolean closeWallet(@Nullable String walletPath) {
        return delegate.closewallet(walletPath);
    }

    @Override
    public Seed getMnemonicSeed(@Nullable String walletPath, @Nullable String password) {
        String result = delegate.getseed(password, walletPath);

        boolean seedIsAbsent = result == null || result.isEmpty();
        if (seedIsAbsent) {
            throw new IllegalStateException("Seed has not been returned by electrum - "
                                            + "maybe you have loaded a watchonly wallet?");
        }

        return Seed.fromPhrase(result);
    }

    @Override
    public boolean isWalletSynchronized(@Nullable String walletPath) {
        return delegate.issynchronized(walletPath);
    }

    @Override
    public Future<?> waitForWalletSynchronization(@Nullable String walletPath) {
        return taskExecutor.submit(() -> delegate.waitforsync(walletPath));
    }

    // ----------- addresses

    @Override
    public List<String> listAddresses(ListAddressParams params) {
        return delegate.listaddresses(
                params.getReceiving(),
                params.getChange(),
                params.getFrozen(),
                params.getUnused(),
                params.getFunded(),
                params.getWalletPath()
        );
    }

    @Override
    public List<AddressWithBalance> listAddressesWithBalance(ListAddressParams params) {
        List<List<String>> result = delegate.listaddresseswithbalance(
                params.getReceiving(),
                params.getChange(),
                params.getFrozen(),
                params.getUnused(),
                params.getFunded(),
                true,
                true,
                params.getWalletPath()
        );

        return result.stream()
                .filter(it -> it.size() >= 2)
                .map(AddressWithBalance::from)
                .toList();
    }

    @Override
    public Optional<String> getUnusedAddress(@Nullable String walletPath) {
        return Optional.ofNullable(delegate.getunusedaddress(walletPath));
    }

    @Override
    public String createNewAddress(@Nullable String walletPath) {
        return delegate.createnewaddress(walletPath);
    }

    @Override
    public boolean isOwnerOfAddress(String address, @Nullable String walletPath) {
        return delegate.ismine(address, walletPath);
    }

    @Override
    public boolean isValidAddress(String address) {
        return delegate.validateaddress(address);
    }

    @Override
    public List<String> getPublicKeys(String address, @Nullable String walletPath) {
        return delegate.getpubkeys(address, walletPath);
    }

    @Override
    public void setLabel(String key, String label, @Nullable String walletPath) {
        delegate.setlabel(key, label, walletPath);
    }

    @Override
    public boolean changeGapLimit(int gapLimit, @Nullable String walletPath) {
        return delegate.changegaplimit(gapLimit, true, walletPath);
    }

    @Override
    public int getMinAcceptableGap(@Nullable String walletPath) {
        return delegate.getminacceptablegap(walletPath);
    }

    @Override
    public boolean addAddressChangedNotificationCallback(String address, URI url) {
        return delegate.notify(address, url.toString());
    }

    @Override
    public boolean removeAddressChangedNotificationCallback(String address) {
        String emptyUrlToRemoveAddressCallback = "";
        return delegate.notify(address, emptyUrlToRemoveAddressCallback);
    }

    // ----------- balances and history

    @Override
    public Balance getBalance(@Nullable String walletPath) {
        return Balance.from(delegate.getbalance(walletPath));
    }

    @Override
    public Balance getAddressBalance(String address) {
        return Balance.from(delegate.getaddressbalance(address));
    }

    @Override
    public Utxos getUtxos(@Nullable String walletPath) {
        return Utxos.fromUnspent(delegate.listunspent(walletPath));
    }

    @Override
    public Utxos getUtxosByAddress(String address) {
        return Utxos.fromAddressUnspent(address, delegate.getaddressunspent(address));
    }

    @Override
    public List<TxHashAndBlockHeight> getAddressHistory(String address) {
        return delegate.getaddresshistory(address).stream()
                .map(TxHashAndBlockHeight::from)
                .toList();
    }

    @Override
    public OnchainHistory getOnchainHistory(OnchainHistoryParams params) {
        List<OnchainHistoryResponse.HistoricTransaction> result = delegate.onchainhistory(
                true,
                params.getYear(),
                false,
                params.getFromHeight(),
                params.getToHeight(),
                params.getWalletPath()
        );

        return OnchainHistory.from(result);
    }

    @Override
    public OnchainSummary getOnchainCapitalGains(OnchainCapitalGainsParams params) {
        return OnchainSummary.from(delegate.onchaincapitalgains(params.getYear(), params.getWalletPath()));
    }

    @Override
    public AddRequestResponse addRequest(AddRequestParams params) {
        return delegate.addrequest(
                params.getAmount().toBtc().toPlainString(),
                params.getMemo(),
                Optional.ofNullable(params.getExpiry()).map(Duration::toSeconds).orElse(null),
                params.getForce(),
                params.getWalletPath()
        );
    }

    // ----------- transactions

    @Override
    public RawTx getRawTransaction(String txid, @Nullable String walletPath) {
        return RawTx.fromHexOrBase64(delegate.gettransaction(txid, walletPath));
    }

    @Override
    public Tx getDeserializedTransaction(RawTx rawTx) {
        return Tx.from(delegate.deserialize(rawTx.getHex()));
    }

    @Override
    public RawTx createTransaction(PaytoParams params) {
        String payto = delegate.payto(
                params.getDestination(),
                params.getAmount(),
                params.getFee(),
                params.getFeeRate(),
                params.getFromAddress(),
                params.getFromCoins(),
                params.getChangeAddress(),
                params.getNoCheck(),
                params.getUnsigned(),
                params.getReplaceByFee(),
                params.getLocktime(),
                params.getAddTransaction(),
                params.getPassword(),
                params.getWalletPath()
        );

        try {
            return RawTx.fromHexOrBase64(payto);
        } catch (Exception e) {
            throw new IllegalStateException("Could not deserialize request", e);
        }
    }

    @Override
    public RawTx createUnsignedTransaction(TxoValue value,
                                           String destinationAddress,
                                           String changeAddress,
                                           TxoValue fee,
                                           @Nullable String walletPath,
                                           @Nullable String password) {
        checkArgument(fee != null, "`fee` must not be null");

        return this.createTransaction(PaytoParams.builder()
                .destination(destinationAddress)
                .amount(value.toBtc().toPlainString())
                .unsigned(true)
                .changeAddress(changeAddress)
                .fee(fee.toBtc().toPlainString())
                .walletPath(walletPath)
                .password(password)
                .build());
    }

    @Override
    public RawTx signTransaction(RawTx tx, @Nullable String walletPath, @Nullable String password) {
        String hex = RawTx.fromHexOrBase64(delegate.signtransaction(tx.getHex(), password, walletPath)).getHex();
        boolean rawTxHasNotChanged = tx.getHex().equals(hex);
        if (rawTxHasNotChanged) {
            throw new IllegalStateException("Transaction has not been signed by electrum - "
                                            + "maybe you have loaded a watchonly wallet?");
        }

        return RawTx.builder()
                .hex(hex)
                .signed(true)
                .build();
    }

    @Override
    public String broadcast(RawTx rawTx) {
        return this.delegate.broadcast(rawTx.getHex());
    }

    // ----------- messages

    @Override
    public String encryptMessage(String publicKeyHex, String plaintext) {
        return delegate.encrypt(publicKeyHex, plaintext);
    }

    @Override
    public String decryptMessage(String publicKeyHex, String encryptedMessage, @Nullable String walletPath, @Nullable String password) {
        return delegate.decrypt(publicKeyHex, encryptedMessage, password, walletPath);
    }

    @Override
    public String signMessage(String address, String message, @Nullable String walletPassphrase) {
        return delegate.signmessage(address, message, walletPassphrase);
    }

    @Override
    public boolean verifyMessage(String address, String signature, String message) {
        return delegate.verifymessage(address, signature, message);
    }

    @Override
    public void close() {
        boolean executorShutdownSuccessful = shutdownAndAwaitTermination(taskExecutor, Duration.ofSeconds(10));
        if (!executorShutdownSuccessful) {
            log.warn("unclean shutdown of executor service");
        }

        if (transportResource != null) {
            try {
                transportResource.close();
            } catch (Exception e) {
                log.warn("Error while closing transport resource", e);
            }
        }
    }
}
