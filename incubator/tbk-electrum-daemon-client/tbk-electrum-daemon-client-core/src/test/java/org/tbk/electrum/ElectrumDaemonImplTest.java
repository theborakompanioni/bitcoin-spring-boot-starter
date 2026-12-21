package org.tbk.electrum;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tbk.electrum.model.ListAddressParams;
import org.tbk.electrum.model.AddressWithBalance;
import org.tbk.electrum.model.Outpoint;
import org.tbk.electrum.model.Payment;
import org.tbk.electrum.model.RawTx;
import org.tbk.electrum.model.TxoValue;
import org.tbk.electrum.model.Wallet;
import org.tbk.electrum.model.CreateParams;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ElectrumDaemonImplTest {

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
    void itShouldReportFinalizedHexTransactionAsSigned() {
        // a (truncated) hex serialized transaction
        daemon.result("\"0200000001\"");

        RawTx rawTx = sut.wallet("wallet").getRawTransaction("txid");

        assertThat(rawTx.getHex(), is("0200000001"));
        assertThat(rawTx.isUnsigned(), is(false));
        assertThat(daemon.lastRequest().method(), is("gettransaction"));
        assertThat(param("txid"), is("txid"));
        assertThat(param("wallet_path"), is("wallet"));
    }

    @Test
    void itShouldRequireWalletPath() {
        assertThrows(NullPointerException.class, () -> sut.wallet((String) null));
    }

    @Test
    void itShouldExcludePasswordFromWalletToString() {
        ElectrumWallet wallet = sut.wallet("/wallet", "s3cr3t");

        assertThat(wallet.getPath(), is("/wallet"));
        assertThat(wallet.toString(), containsString("/wallet"));
        assertThat(wallet.toString(), not(containsString("s3cr3t")));
    }

    @Test
    void itShouldReportPsbtAsUnsigned() {
        // base64 encoded psbt magic bytes ("psbt" + 0xff)
        daemon.result("\"cHNidP8=\"");

        RawTx rawTx = sut.wallet("wallet").getRawTransaction("txid");

        assertThat(rawTx.getHex(), is("70736274ff"));
        assertThat(rawTx.isUnsigned(), is(true));
    }

    @Test
    void itShouldReportPartiallySignedPsbtAsUnsigned() {
        // base64 encoded psbt magic bytes ("psbt" + 0xff) + one more byte
        daemon.result("\"cHNidP8A\"");

        RawTx rawTx = sut.wallet("wallet").signTransaction(RawTx.builder().hex("70736274").build());

        assertThat(rawTx.getHex(), is("70736274ff00"));
        assertThat(rawTx.isUnsigned(), is(true));
        assertThat(daemon.lastRequest().method(), is("signtransaction"));
        assertThat(param("tx"), is("70736274"));
        assertThat(param("wallet_path"), is("wallet"));
        assertThat(daemon.lastRequest().params().has("password"), is(false));
    }

    @Test
    void itShouldReportFinalizedTransactionAsSigned() {
        daemon.result("\"0200000001\"");

        RawTx rawTx = sut.wallet("wallet").signTransaction(RawTx.builder().hex("70736274ff00").build());

        assertThat(rawTx.getHex(), is("0200000001"));
        assertThat(rawTx.isUnsigned(), is(false));
    }

    @Test
    void itShouldRejectUnchangedTransaction() {
        daemon.result("\"cHNidP8A\"");

        assertThrows(IllegalStateException.class, () -> sut.wallet("wallet").signTransaction(RawTx.builder().hex("70736274ff00").build()));
    }

    @Test
    void itShouldPassWalletPathWhenSigningMessages() {
        daemon.result("\"signature\"");

        assertThat(sut.wallet("/wallet", "password").signMessage("address", "message"), is("signature"));

        assertThat(daemon.lastRequest().method(), is("signmessage"));
        assertThat(param("address"), is("address"));
        assertThat(param("message"), is("message"));
        assertThat(param("password"), is("password"));
        assertThat(param("wallet_path"), is("/wallet"));
    }

    @Test
    void itShouldCreateUnencryptedWalletWithoutPassword() {
        daemon.result("""
                {"seed": "abandon ability", "path": "/wallet", "msg": "Please keep your seed in a safe place"}
                """);

        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("/wallet")
                .encryptFile(false)
                .build());

        assertThat(wallet.getPath(), is("/wallet"));
        assertThat(wallet.getSeed().getPhrase(), is("abandon ability"));
        assertThat(daemon.lastRequest().method(), is("create"));
        assertThat(paramNames(), contains("encrypt_file", "wallet_path"));
        assertThat(daemon.lastRequest().params().get("encrypt_file").asBoolean(), is(false));
    }

    @Test
    void itShouldRejectEncryptedWalletWithoutPassword() {
        assertThrows(IllegalArgumentException.class, () -> sut.createWallet(CreateParams.builder()
                .walletPath("/wallet")
                .encryptFile(true)
                .build()));

        assertThat(daemon.requests(), is(empty()));
    }

    @Test
    void itShouldListAddressesWithBalanceAndLabels() {
        daemon.result("""
                [["bcrt1qaddress0", "0.", "''"], ["bcrt1qaddress1", "0.00021", "'label'"]]
                """);

        List<AddressWithBalance> result = sut.wallet("/wallet").listAddressesWithBalance(ListAddressParams.all());

        assertThat(result, hasSize(2));
        assertThat(result.get(1).getBalance(), is(TxoValue.of(21_000L)));
        assertThat(result.get(1).getLabel(), is(Optional.of("label")));
        assertThat(daemon.lastRequest().method(), is("listaddresses"));
        assertThat(paramNames(), contains("wallet_path", "balance", "labels"));
    }

    @Test
    void itShouldSendPaymentWithDefaults() {
        daemon.result("\"0200000001\"");

        RawTx rawTx = sut.wallet("wallet", "password").createTransaction(Payment.to("address", TxoValue.of(2_100L)));

        assertThat(rawTx.isUnsigned(), is(false));
        JsonNode params = daemon.lastRequest().params();
        assertThat(daemon.lastRequest().method(), is("payto"));
        assertThat(param("destination"), is("address"));
        assertThat(param("amount"), is("0.00002100"));
        assertThat(params.get("unsigned").asBoolean(), is(false));
        assertThat(params.get("rbf").asBoolean(), is(true));
        assertThat(params.get("addtransaction").asBoolean(), is(false));
        assertThat(param("password"), is("password"));
        assertThat(param("wallet_path"), is("wallet"));
        for (String absent : List.of("fee", "feerate", "from_addr", "from_coins", "change_addr", "locktime")) {
            assertThat(absent, params.has(absent), is(false));
        }
    }

    @Test
    void itShouldSendPaymentWithAllOptions() {
        daemon.result("\"cHNidP8=\"");

        RawTx rawTx = sut.wallet("wallet").createUnsignedTransaction(Payment.allTo("address")
                .withFeeRate(1_234L)
                .withFromAddress("from")
                .withFromCoins(List.of(Outpoint.of("txid0", 0), Outpoint.of("txid1", 7)))
                .withChangeAddress("change")
                .withLocktime(42L)
                .withReplaceByFee(false)
                .withAddTransaction(true));

        assertThat(rawTx.isUnsigned(), is(true));
        JsonNode params = daemon.lastRequest().params();
        assertThat(param("amount"), is("!"));
        // sat/kvB -> sat/vB
        assertThat(param("feerate"), is("1.234"));
        assertThat(param("from_addr"), is("from"));
        assertThat(param("from_coins"), is("txid0:0,txid1:7"));
        assertThat(param("change_addr"), is("change"));
        assertThat(params.get("locktime").asLong(), is(42L));
        assertThat(params.get("unsigned").asBoolean(), is(true));
        assertThat(params.get("rbf").asBoolean(), is(false));
        assertThat(params.get("addtransaction").asBoolean(), is(true));
        assertThat(params.has("fee"), is(false));
        assertThat(params.has("password"), is(false));
    }

    @Test
    void itShouldSendAbsoluteFee() {
        daemon.result("\"0200000001\"");

        sut.wallet("wallet").createTransaction(Payment.to("address", TxoValue.of(1L)).withFee(TxoValue.of(2_100L)));

        assertThat(param("fee"), is("0.00002100"));
        assertThat(param("amount"), is("0.00000001"));
    }

    @Test
    void itShouldFreezeAndUnfreeze() {
        daemon.result("true");
        daemon.result("true");
        daemon.result("true");
        daemon.result("false");

        assertThat(sut.wallet("wallet").freezeAddress("address"), is(true));
        assertThat(daemon.lastRequest().method(), is("freeze"));
        assertThat(param("address"), is("address"));
        assertThat(param("wallet_path"), is("wallet"));

        assertThat(sut.wallet("wallet").unfreezeAddress("address"), is(true));
        assertThat(daemon.lastRequest().method(), is("unfreeze"));

        assertThat(sut.wallet("wallet").freezeCoin(Outpoint.of("txid", 1)), is(true));
        assertThat(daemon.lastRequest().method(), is("freeze_utxo"));
        assertThat(param("coin"), is("txid:1"));

        assertThat(sut.wallet("wallet").unfreezeCoin(Outpoint.of("txid", 1)), is(false));
        assertThat(daemon.lastRequest().method(), is("unfreeze_utxo"));
    }

    @Test
    void itShouldChangeGapLimit() {
        daemon.result("true");

        assertThat(sut.wallet("/wallet").changeGapLimit(42), is(true));

        assertThat(daemon.lastRequest().method(), is("changegaplimit"));
        assertThat(daemon.lastRequest().params().get("new_limit").asInt(), is(42));
        assertThat(daemon.lastRequest().params().get("iknowwhatimdoing").asBoolean(), is(true));
    }

    @Test
    void itShouldAddAndRemoveNotificationCallback() {
        daemon.result("true").result("true");

        sut.addAddressChangedNotificationCallback("address", URI.create("http://localhost/callback"));
        assertThat(daemon.lastRequest().method(), is("notify"));
        assertThat(param("URL"), is("http://localhost/callback"));

        sut.removeAddressChangedNotificationCallback("address");
        assertThat(param("URL"), is(""));
    }

    @Test
    void itShouldReturnTrueOnceWalletIsSynchronized() {
        daemon.result("false").result("false").result("true");

        assertThat(sut.wallet("/wallet").awaitSynchronization(Duration.ofSeconds(5)), is(true));

        assertThat(daemon.requests(), hasSize(3));
        assertThat(daemon.lastRequest().method(), is("is_synchronized"));
        assertThat(param("wallet_path"), is("/wallet"));
    }

    @Test
    void itShouldReturnFalseIfWalletIsNotSynchronizedInTime() {
        for (int i = 0; i < 100; i++) {
            daemon.result("false");
        }

        assertThat(sut.wallet("/wallet").awaitSynchronization(Duration.ofMillis(300)), is(false));
    }

    @Test
    void itShouldReturnTrueOnceServerIsConnected() {
        daemon.result(getInfo(false)).result(getInfo(true));

        assertThat(sut.awaitServerConnection(Duration.ofSeconds(5)), is(true));

        assertThat(daemon.requests(), hasSize(2));
        assertThat(daemon.lastRequest().method(), is("getinfo"));
    }

    @Test
    void itShouldPropagateErrorsWhileWaiting() {
        daemon.error(1, "wallet not loaded", "UserFacingException('wallet not loaded')");

        assertThrows(ElectrumRpcException.class, () -> sut.wallet("/wallet").awaitSynchronization(Duration.ofSeconds(5)));
    }

    @Test
    void itShouldNotCallDaemonAfterClose() {
        sut.close();

        assertThrows(ElectrumException.class, () -> sut.isValidAddress("address"));
        assertThat(daemon.requests(), is(empty()));
    }

    private String param(String name) {
        return daemon.lastRequest().params().get(name).asString();
    }

    private List<String> paramNames() {
        JsonNode params = daemon.lastRequest().params();
        return params.propertyNames().stream().toList();
    }

    private static String getInfo(boolean connected) {
        return """
                {"network": "regtest", "path": "/home/electrum/.electrum/regtest", "server": "electrumx",
                 "blockchain_height": 101, "server_height": 101, "spv_nodes": 1, "connected": %s,
                 "auto_connect": false, "version": "4.8.4", "fee_estimates": {}}
                """.formatted(connected);
    }
}
