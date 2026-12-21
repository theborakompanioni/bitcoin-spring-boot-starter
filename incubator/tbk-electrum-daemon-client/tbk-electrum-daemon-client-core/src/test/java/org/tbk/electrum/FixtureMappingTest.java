package org.tbk.electrum;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tbk.electrum.model.ListAddressParams;
import org.tbk.electrum.model.*;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Maps responses recorded from electrum (see {@code ElectrumResponseRecorderTest}).
 */
class FixtureMappingTest {
    private static final String WALLET_PATH = "/home/electrum/.electrum/regtest/wallets/default_wallet";
    private static final String FUNDED_ADDRESS = "bcrt1qyxgzvy4k99fnpzhxmljtp65n8852dls48lujka";
    private static final String FUNDING_TXID = "243cc0e454d554b40fa98ade4e41eda15675452c147312ded834495ae2145526";
    private static final TxoValue FUNDING_AMOUNT = TxoValue.of(21_000L);
    private static final String LABEL = "it's \"quoted\" ünïcödé ₿";

    private StubDaemon daemon;

    private ElectrumDaemon sut;

    @BeforeEach
    void setUp() {
        daemon = new StubDaemon();
        sut = daemon.client();
    }

    @AfterEach
    void tearDown() {
        sut.close();
        daemon.close();
    }

    @Test
    void version() {
        fixture("version");

        Version version = sut.daemonVersion();

        assertThat(version.getVersion(), is("4.8.4"));
        assertThat(version.getSemanticVersion().orElseThrow().getMinor(), is(8));
    }

    @Test
    void versionInfo() {
        fixture("version_info");

        Map<String, String> versionInfo = sut.daemonVersionInfo();

        assertThat(versionInfo, hasEntry("electrum.version", "4.8.4"));
    }

    @Test
    void getinfo() {
        fixture("getinfo");

        DaemonInfo info = sut.getInfo();

        assertThat(info.getNetwork(), is("regtest"));
        assertThat(info.isConnected(), is(true));
        assertThat(info.getServerHeight(), is(7));
    }

    @Test
    void getfeerate() {
        fixture("getfeerate");

        Feerate feerate = sut.getFeerate();

        assertThat(feerate.getPolicy(), is("eta:2"));
        assertThat(feerate.getSatPerKvbyte(), is(150_000L));
        assertThat(feerate.getSatPerVbyte(), is(new BigDecimal("150.000")));
    }

    @Test
    void getconfigError() {
        fixture("getconfig-error");

        ElectrumRpcException e = assertThrows(ElectrumRpcException.class, () -> sut.getConfig("non_existing_config_key"));

        assertThat(e.getCode(), is(2));
        assertThat(e.getMessage(), is("internal error while executing RPC"));
        assertThat(e.getDaemonException(), is(Optional.of("KeyError(\"No ConfigVar with key='non_existing_config_key'\")")));
    }

    @Test
    void getbalanceError() {
        fixture("getbalance-error");

        ElectrumRpcException e = assertThrows(ElectrumRpcException.class, () -> sut.wallet("/non/existing/wallet").getBalance());

        assertThat(e.getCode(), is(1));
        assertThat(e.getMessage(), is("wallet not loaded"));
        assertThat(e.getDaemonException(), is(Optional.empty()));
    }

    @Test
    void getbalance() {
        fixture("getbalance");

        Balance balance = sut.wallet(WALLET_PATH).getBalance();

        assertThat(balance.getConfirmed(), is(FUNDING_AMOUNT));
        assertThat(balance.getUnconfirmed(), is(TxoValue.zero()));
        assertThat(balance.getUnmatured(), is(TxoValue.zero()));
        assertThat(balance.getLightning(), is(TxoValue.zero()));
    }

    @Test
    void listaddressesWithBalanceAndLabels() {
        fixture("listaddresses-balance-labels");

        List<AddressWithBalance> addresses = sut.wallet(WALLET_PATH).listAddressesWithBalance(ListAddressParams.all());

        assertThat(addresses, hasSize(greaterThan(20)));
        AddressWithBalance funded = addresses.stream()
                .filter(it -> FUNDED_ADDRESS.equals(it.getAddress()))
                .findFirst()
                .orElseThrow();
        assertThat(funded.getBalance(), is(FUNDING_AMOUNT));
        assertThat(funded.getLabel(), is(Optional.of(LABEL)));
        assertThat(addresses.stream().filter(it -> it.getLabel().isPresent()).toList(), hasSize(1));
    }

    @Test
    void listunspent() {
        fixture("listunspent");

        Utxos utxos = sut.wallet(WALLET_PATH).getUtxos();

        assertThat(utxos.getUtxos(), hasSize(1));
        Utxo utxo = utxos.getUtxos().getFirst();
        assertThat(utxo.getTxHash(), is(FUNDING_TXID));
        assertThat(utxo.getTxPos(), is(0));
        assertThat(utxo.getHeight(), is(109L));
        assertThat(utxo.getValue(), is(FUNDING_AMOUNT));
        assertThat(utxo.getAddress(), is(Optional.of(FUNDED_ADDRESS)));
    }

    @Test
    void getaddressbalance() {
        fixture("getaddressbalance");

        Balance balance = sut.getAddressBalance(FUNDED_ADDRESS);

        assertThat(balance.getConfirmed(), is(FUNDING_AMOUNT));
        assertThat(balance.getUnconfirmed(), is(TxoValue.zero()));
    }

    @Test
    void getaddressunspent() {
        fixture("getaddressunspent");

        Utxos utxos = sut.getUtxosByAddress(FUNDED_ADDRESS);

        assertThat(utxos.getUtxos(), hasSize(1));
        Utxo utxo = utxos.getUtxos().getFirst();
        assertThat(utxo.getTxHash(), is(FUNDING_TXID));
        assertThat(utxo.getTxPos(), is(0));
        assertThat(utxo.getHeight(), is(109L));
        assertThat(utxo.getValue(), is(FUNDING_AMOUNT));
        assertThat(utxo.getAddress(), is(Optional.of(FUNDED_ADDRESS)));
    }

    @Test
    void getaddresshistory() {
        fixture("getaddresshistory");

        List<TxHashAndBlockHeight> history = sut.getAddressHistory(FUNDED_ADDRESS);

        assertThat(history, hasSize(1));
        assertThat(history.getFirst().getTxHash(), is(FUNDING_TXID));
        assertThat(history.getFirst().getHeight(), is(Optional.of(109L)));
        assertThat(history.getFirst().isConfirmed(), is(true));
    }

    @Test
    void onchainHistory() {
        fixture("onchain_history");

        OnchainHistory history = sut.wallet(WALLET_PATH).getOnchainHistory();

        assertThat(history.getTransactions(), hasSize(1));
        OnchainHistory.Transaction tx = history.getTransactions().getFirst();
        assertThat(tx.getTxHash(), is(FUNDING_TXID));
        assertThat(tx.getValue(), is(FUNDING_AMOUNT));
        assertThat(tx.getBalance(), is(FUNDING_AMOUNT));
        assertThat(tx.isIncoming(), is(true));
        assertThat(tx.getConfirmations(), is(1L));
        assertThat(tx.getHeight(), is(Optional.of(109L)));
        assertThat(tx.getTxPosInBlock(), is(Optional.of(1)));
        assertThat(tx.getTimestamp(), is(Optional.of(Instant.ofEpochSecond(1797865748L))));
        assertThat(tx.getLabel(), is(Optional.of(LABEL)));
        assertThat(tx.getInputs(), hasSize(2));
        assertThat(tx.getOutputs(), hasSize(2));
        assertThat(tx.getOutputs().getFirst().getValue(), is(FUNDING_AMOUNT));
        assertThat(tx.getOutputs().getFirst().getAddress(), is(Optional.of(FUNDED_ADDRESS)));
    }

    @Test
    void onchainCapitalGains() {
        fixture("onchain_capital_gains");

        OnchainSummary summary = sut.wallet(WALLET_PATH).getOnchainCapitalGains();

        assertThat(summary.getStartBalance(), is(TxoValue.zero()));
        assertThat(summary.getEndBalance(), is(FUNDING_AMOUNT));
        assertThat(summary.getIncoming(), is(FUNDING_AMOUNT));
        assertThat(summary.getOutgoing(), is(TxoValue.zero()));
    }

    @Test
    void listWallets() {
        fixture("list_wallets");

        List<OpenWallet> wallets = sut.listOpenWallets();

        assertThat(wallets, hasSize(2));
        assertThat(wallets.getFirst().getPath(), is(WALLET_PATH));
        assertThat(wallets.getFirst().isSynced(), is(true));
        assertThat(wallets.getFirst().isUnlocked(), is(true));
    }

    @Test
    void addRequest() {
        fixture("add_request");

        PaymentRequest request = sut.wallet(WALLET_PATH).addRequest(AddRequestParams.builder()
                .amount(FUNDING_AMOUNT)
                .memo("memo")
                .expiry(Duration.ofHours(1))
                .build());

        assertThat(request.getId(), is("b5890f8a86"));
        assertThat(request.getAmount(), is(Optional.of(FUNDING_AMOUNT)));
        assertThat(request.getMessage(), is("memo"));
        assertThat(request.getExpiry(), is(Duration.ofHours(1)));
        assertThat(request.getTimestamp(), is(Instant.ofEpochSecond(1797865745L)));
        assertThat(request.getStatus(), is(0));
        assertThat(request.getAddress(), is("bcrt1q9edm5yjs08xmczqxeaap4rvpr03z7f6gw9e3fu"));
        assertThat(request.getUri().orElseThrow(), startsWith("bitcoin:bcrt1q9edm5yjs08xmczqxeaap4rvpr03z7f6gw9e3fu?amount=0.00021"));
        assertThat(request.getTxids(), is(empty()));
    }

    @Test
    void gettransactionAndDeserialize() {
        fixture("gettransaction");
        fixture("deserialize");

        RawTx rawTx = sut.wallet(WALLET_PATH).getRawTransaction(FUNDING_TXID);
        assertThat(rawTx.isUnsigned(), is(false));

        Tx tx = sut.getDeserializedTransaction(rawTx);
        assertThat(daemon.lastRequest().params().get("tx").asString(), is(rawTx.getHex()));
        assertThat(tx.getLocktime(), is(108L));
        assertThat(tx.getInputs(), hasSize(2));
        // finalized transactions do not contain input values
        tx.getInputs().forEach(it -> assertThat(it.getValue(), is(Optional.empty())));
        assertThat(tx.getOutputs(), hasSize(2));
        assertThat(tx.getOutputs().getFirst().getValue(), is(FUNDING_AMOUNT));
        assertThat(tx.getOutputs().getFirst().getAddress(), is(Optional.of(FUNDED_ADDRESS)));
    }

    @Test
    void paytoUnsignedAndDeserialize() {
        fixture("payto-unsigned");
        fixture("deserialize-psbt");

        RawTx psbt = sut.wallet(WALLET_PATH).createUnsignedTransaction(Payment.to("bcrt1qdestination", TxoValue.of(2_100L))
                .withFee(TxoValue.of(2_100L))
                .withLocktime(1L));
        assertThat(psbt.isUnsigned(), is(true));
        assertThat(psbt.getHex(), startsWith("70736274ff"));

        Tx tx = sut.getDeserializedTransaction(psbt);
        assertThat(tx.getLocktime(), is(1L));
        assertThat(tx.getInputs(), hasSize(1));
        assertThat(tx.getInputs().getFirst().getTxHash(), is(FUNDING_TXID));
        assertThat(tx.getInputs().getFirst().getValue(), is(Optional.of(FUNDING_AMOUNT)));
        assertThat(tx.getInputs().getFirst().getAddress(), is(Optional.of(FUNDED_ADDRESS)));

        long outputs = tx.getOutputs().stream().mapToLong(it -> it.getValue().getValue()).sum();
        assertThat(FUNDING_AMOUNT.getValue() - outputs, is(2_100L));
    }

    private void fixture(String name) {
        String path = "/fixtures/electrum/%s.json".formatted(name);
        try (var in = FixtureMappingTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("fixture not found: " + path);
            }
            daemon.respond(200, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
