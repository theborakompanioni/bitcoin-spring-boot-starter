package org.tbk.electrum;

import lombok.extern.slf4j.Slf4j;
import org.awaitility.Awaitility;
import org.bitcoinj.base.Address;
import org.bitcoinj.base.Coin;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.core.Transaction;
import org.bitcoinj.params.RegTestParams;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.bitcoin.regtest.electrum.faucet.ElectrumRegtestFaucet;
import org.tbk.bitcoin.regtest.mining.RegtestMiner;
import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Slf4j
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElectrumDaemonClientContainerWithFundsTest {
    // an address not controlled by wallet (taken from "second_wallet")
    private static final String addressNotControlledByWallet = "bcrt1q4m4fds2rdtgde67ws5aema2a2wqvv7uzyxqc4j";

    @SpringBootApplication(proxyBeanMethods = false)
    public static class ElectrumDaemonContainerWithFundsTestApplication {
        public static void main(String[] args) {
            new SpringApplicationBuilder()
                    .sources(ElectrumDaemonContainerWithFundsTestApplication.class)
                    .web(WebApplicationType.NONE)
                    .run(args);
        }

        @Bean
        @Primary
        WalletParams defaultWalletParams() {
            return WalletParams.builder()
                    .walletPath("/home/electrum/.electrum/regtest/wallets/default_wallet")
                    .build();
        }
    }

    @Autowired
    private RegtestMiner regtestMiner;

    @Autowired
    private ElectrumRegtestFaucet electrumRegtestFaucet;

    @Autowired
    private ElectrumDaemon sut;

    @Autowired
    private WalletParams defaultWalletParams;

    @BeforeEach
    void tryLoadWallet() {
        try {
            log.trace("Load default wallet before test case...");
            sut.wallet(defaultWalletParams).load();
            log.trace("Successfully loaded default wallet before test case.");
        } catch (Exception e) {
            throw new IllegalStateException("Could not load default wallet.");
        }
    }

    @BeforeEach
    void waitForWalletSynchronization() throws Exception {
        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));
    }

    @Test
    void testGetUtxos() throws Exception {
        Utxos utxosBefore = sut.wallet(defaultWalletParams).getUtxos();

        String address0 = sut.wallet(defaultWalletParams).createNewAddress();

        Coin requestAmount = Coin.valueOf(21_000);
        Sha256Hash txHash = electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), address0),
                requestAmount
        ).block(Duration.ofSeconds(90));
        assertThat(txHash, is(notNullValue()));

        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        Utxos utxosAfter = sut.wallet(defaultWalletParams).getUtxos();
        assertThat(utxosAfter.getUtxos(), hasSize(utxosBefore.getUtxos().size() + 1));

        Utxo utxo = utxosAfter.getUtxos().stream()
                .filter(it -> txHash.equals(Sha256Hash.wrap(it.getTxHash())))
                .findFirst()
                .orElse(null);
        assertThat(utxo, is(notNullValue()));
        assertThat(utxo.getValue().getValue(), is(requestAmount.getValue()));
    }

    @Test
    void testPayto() throws Exception {
        String address0 = sut.wallet(defaultWalletParams).createNewAddress();

        electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), address0),
                Coin.valueOf(42_000)
        ).block(Duration.ofSeconds(90));

        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        String destinationAddress = sut.wallet(defaultWalletParams).createNewAddress();

        String changeAddress = sut.wallet(defaultWalletParams).createNewAddress();

        Coin sendAmount = Coin.valueOf(2_100);
        Coin fee = Coin.valueOf(2_100);
        RawTx rawTx = sut.wallet(defaultWalletParams).createTransaction(Payment.to(destinationAddress, TxoValue.of(sendAmount.getValue()))
                        .withChangeAddress(changeAddress)
                        .withFee(TxoValue.of(fee.getValue()))
                        .withAddTransaction(true)
                        .withLocktime(1L));

        assertThat(rawTx, is(notNullValue()));
        assertThat(rawTx.getHex(), is(not(emptyOrNullString())));

        Tx deserializedTx = sut.getDeserializedTransaction(rawTx);
        assertThat(deserializedTx, is(notNullValue()));
        assertThat(deserializedTx.getOutputs(), hasSize(2));
        assertThat(deserializedTx.getLocktime(), is(1L));

        int heightBeforeBroadcast = sut.getInfo().getServerHeight();
        String txid = sut.broadcast(rawTx);
        assertThat(txid, is(not(emptyOrNullString())));

        // Check that the **unconfirmed** transaction is in the onchain history
        OnchainHistory historyWithUnconfirmedTransactions = sut.wallet(defaultWalletParams).getOnchainHistory(OnchainHistoryParams.builder()
                // **ATTENTION**: toHeight/fromHeight cannot be used since tx is almost certainly unconfirmed
                .build());
        OnchainHistory.Transaction unconfirmedTx = historyWithUnconfirmedTransactions.getTransactions().stream()
                .filter(it -> txid.equalsIgnoreCase(it.getTxHash()))
                .findFirst()
                .orElse(null);
        assertThat("Transaction should be in onchain history", unconfirmedTx, is(notNullValue()));
        assertThat(unconfirmedTx.isIncoming(), is(false));
        assertThat(unconfirmedTx.getValue().getValue(), is(sendAmount.negate().getValue()));
        assertThat(unconfirmedTx.getOutputs(), hasSize(2));
        assertThat(unconfirmedTx.getConfirmations(), is(greaterThanOrEqualTo(0L)));

        OnchainHistory.HistoryTxOutput destinationTxout = unconfirmedTx.getOutputs().stream()
                .filter(it -> destinationAddress.equals(it.getAddress().orElse(null)))
                .findFirst()
                .orElseThrow();
        assertThat(destinationTxout, is(notNullValue()));
        assertThat(destinationTxout.getValue().getValue(), is(sendAmount.getValue()));

        OnchainHistory.HistoryTxOutput changeTxout = unconfirmedTx.getOutputs().stream()
                .filter(it -> changeAddress.equals(it.getAddress().orElse(null)))
                .findFirst()
                .orElse(null);
        assertThat(changeTxout, is(notNullValue()));

        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        int heightAfterBroadcast = sut.getInfo().getServerHeight();
        regtestMiner.mineBlocks(1);
        waitForBlockHeightIncrease(sut, heightAfterBroadcast).block(Duration.ofSeconds(30));

        // tx might not have been mined the first time - mine a second block to be sure
        int heightAfterBroadcast2 = sut.getInfo().getServerHeight();
        regtestMiner.mineBlocks(1);
        waitForBlockHeightIncrease(sut, heightAfterBroadcast2).block(Duration.ofSeconds(30));

        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        // Check that the **confirmed** transaction is in the onchain history
        OnchainHistory historyWithoutUnconfirmedTransactions = sut.wallet(defaultWalletParams).getOnchainHistory(OnchainHistoryParams.builder()
                // fromHeight/toHeight can be used since tx is confirmed
                .fromHeight(heightBeforeBroadcast)
                .toHeight(Integer.MAX_VALUE)
                .build());
        OnchainHistory.Transaction confirmedTx = historyWithoutUnconfirmedTransactions.getTransactions().stream()
                .filter(it -> unconfirmedTx.getTxHash().equals(it.getTxHash()))
                .findFirst()
                .orElse(null);
        assertThat("Transaction should be in onchain history", confirmedTx, is(notNullValue()));
        assertThat("tx has is the same", confirmedTx.getTxHash(), is(unconfirmedTx.getTxHash()));
        assertThat(confirmedTx.isIncoming(), is(unconfirmedTx.isIncoming()));
        assertThat(confirmedTx.getValue().getValue(), is(unconfirmedTx.getValue().getValue()));
        assertThat(confirmedTx.getOutputs(), hasSize(unconfirmedTx.getOutputs().size()));
        assertThat(confirmedTx.getConfirmations(), is(greaterThanOrEqualTo(1L)));
        assertThat(confirmedTx.getHeight().isPresent(), is(true));
        assertThat(confirmedTx.getTxPosInBlock().isPresent(), is(true));
        assertThat(confirmedTx.getTimestamp().isPresent(), is(true));
    }

    @Test
    void testGetAddressHistory() {
        String address0 = sut.wallet(defaultWalletParams).createNewAddress();

        List<TxHashAndBlockHeight> addressHistorBefore = sut.getAddressHistory(address0);
        assertThat("sanity check - address has no history yet", addressHistorBefore, hasSize(0));

        Sha256Hash txHash = electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), address0),
                Coin.valueOf(21_000)
        ).block(Duration.ofSeconds(90));
        assertThat(txHash, is(notNullValue()));

        List<TxHashAndBlockHeight> addressHistoryAfter = sut.getAddressHistory(address0);
        assertThat("address now has a history entry", addressHistoryAfter, hasSize(1));

        TxHashAndBlockHeight txHashAndBlockHeight = addressHistoryAfter.stream()
                .filter(it -> it.getTxHash().equals(txHash.toString()))
                .findFirst()
                .orElse(null);
        assertThat(txHashAndBlockHeight, is(notNullValue()));

        if (txHashAndBlockHeight.getHeight().isEmpty()) {
            List<Sha256Hash> blockHashes = regtestMiner.mineBlocks(1);
            assertThat("a block was mined", blockHashes.size(), is(greaterThanOrEqualTo(1)));
        }

        Awaitility.await().atMost(Duration.ofSeconds(60)).until(() -> {
            List<TxHashAndBlockHeight> refetchedAddressHistory = sut.getAddressHistory(address0);
            return refetchedAddressHistory.stream()
                    .filter(it -> it.getTxHash().equals(txHash.toString()))
                    .findFirst()
                    .flatMap(TxHashAndBlockHeight::getHeight)
                    .orElse(0L);
        }, is(greaterThanOrEqualTo(0L)));
    }

    @Test
    void testDeserializeUnsignedTransaction() throws Exception {
        String address0 = sut.wallet(defaultWalletParams).createNewAddress();
        electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), address0),
                Coin.valueOf(42_000)
        ).block(Duration.ofSeconds(90));

        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        TxoValue fee = TxoValue.of(2_100L);
        RawTx rawTx = sut.wallet(defaultWalletParams).createUnsignedTransaction(Payment.to(sut.wallet(defaultWalletParams).createNewAddress(), TxoValue.of(2_100L))
                        .withChangeAddress(sut.wallet(defaultWalletParams).createNewAddress())
                        .withFee(fee));
        assertThat(rawTx.isUnsigned(), is(true));

        Tx deserializedTx = sut.getDeserializedTransaction(rawTx);

        long inputSum = deserializedTx.getInputs().stream()
                .mapToLong(it -> it.getValue().orElseThrow().getValue())
                .sum();
        long outputSum = deserializedTx.getOutputs().stream()
                .mapToLong(it -> it.getValue().getValue())
                .sum();
        assertThat(inputSum - outputSum, is(fee.getValue()));
    }

    @Test
    void testDeserializeTransaction() {
        String address0 = sut.wallet(defaultWalletParams).createNewAddress();

        Coin requestAmount = Coin.valueOf(21_000);
        Sha256Hash txHash = electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), address0),
                requestAmount
        ).block(Duration.ofSeconds(90));
        assertThat(txHash, is(notNullValue()));

        RawTx rawTx = sut.wallet(defaultWalletParams).getRawTransaction(txHash.toString());
        assertThat(rawTx, is(notNullValue()));
        assertThat(rawTx.getHex(), is(not(emptyOrNullString())));

        Tx deserializedTx = sut.getDeserializedTransaction(rawTx);
        assertThat(deserializedTx, is(notNullValue()));

        Tx.TxOutput txOutput = deserializedTx.getOutputs().stream()
                .filter(it -> address0.equals(it.getAddress().orElse(null)))
                .findFirst()
                .orElse(null);
        assertThat(txOutput, is(notNullValue()));
        assertThat(txOutput.getValue().getValue(), is(requestAmount.getValue()));
    }

    @Test
    void testDeserializeTransactionFromTxOfOtherWallet() {
        Coin requestAmount = Coin.valueOf(21_000);
        Sha256Hash txHash = electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), addressNotControlledByWallet),
                requestAmount
        ).block(Duration.ofSeconds(90));
        assertThat(txHash, is(notNullValue()));

        RawTx rawTx = sut.wallet(defaultWalletParams).getRawTransaction(txHash.toString());
        Tx deserializedTx = sut.getDeserializedTransaction(rawTx);
        assertThat(deserializedTx, is(notNullValue()));

        Tx.TxOutput txOutput = deserializedTx.getOutputs().stream()
                .filter(it -> addressNotControlledByWallet.equals(it.getAddress().orElse(null)))
                .findFirst()
                .orElse(null);
        assertThat(txOutput, is(notNullValue()));
        assertThat(txOutput.getValue().getValue(), is(requestAmount.getValue()));
    }

    @Test
    void testDeserializeTransactionFromCoinbase() {
        Balance balanceBefore = sut.wallet(defaultWalletParams).getBalance();

        String address0 = sut.wallet(defaultWalletParams).createNewAddress();
        List<Sha256Hash> blocks = regtestMiner.mineBlocks(1, () -> Address.fromString(RegTestParams.get(), address0));
        assertThat(blocks, hasSize(1));

        Balance balanceAfter = Flux.interval(Duration.ofMillis(100))
                .map(it -> sut.wallet(defaultWalletParams).isSynchronized())
                .map(it -> sut.wallet(defaultWalletParams).getBalance())
                .filter(it -> it.getTotal().getValue() > balanceBefore.getTotal().getValue())
                .blockFirst(Duration.ofSeconds(60));
        assertThat(balanceAfter, is(notNullValue()));

        assertThat("unmatured or total increased",balanceAfter.getUnmatured().getValue() > balanceBefore.getUnmatured().getValue()
                || balanceAfter.getTotal().getValue() > balanceBefore.getTotal().getValue(), is(true));

        List<TxHashAndBlockHeight> addressHistory = sut.getAddressHistory(address0);
        assertThat(addressHistory, hasSize(1));

        RawTx rawTx = sut.wallet(defaultWalletParams).getRawTransaction(addressHistory.getFirst().getTxHash());

        Tx deserializedTx = sut.getDeserializedTransaction(rawTx);
        assertThat(deserializedTx, is(notNullValue()));
        assertThat(deserializedTx.getInputs(), hasSize(1));

        Tx.TxInput txInput = deserializedTx.getInputs().getFirst();
        assertThat(txInput.getAddress().isPresent(), is(false));

        Tx.TxOutput txOutput = deserializedTx.getOutputs().stream()
                .filter(it -> address0.equals(it.getAddress().orElse(null)))
                .findFirst()
                .orElse(null);
        assertThat(txOutput, is(notNullValue()));
        assertThat(txOutput.getValue().getValue(), is(greaterThanOrEqualTo(0L)));
    }

    private static Mono<Integer> waitForBlockHeightIncrease(ElectrumDaemon client, int refHeight) {
        return Flux.interval(Duration.ofMillis(100))
                .doOnNext(it -> log.trace("Waiting for wallet to receive new blocks.. ({} attempt)", it))
                .map(it -> client.getInfo().getBlockchainHeight())
                .filter(newBlockchainHeight -> newBlockchainHeight > refHeight)
                .next();
    }

    @Test
    void testPaymentSignalsReplaceByFeeByDefault() {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));

        Tx rbf = createUnsigned(Payment.to(newAddress(), TxoValue.of(2_100L))
                .withFromCoins(List.of(coin)));
        Tx final_ = createUnsigned(Payment.to(newAddress(), TxoValue.of(2_100L))
                .withFromCoins(List.of(coin))
                .withReplaceByFee(false));

        // BIP125: a sequence below 0xfffffffe signals replaceability
        assertThat(rbf.getInputs().getFirst().getSequenceNumber(), is(lessThan(0xfffffffeL)));
        assertThat(final_.getInputs().getFirst().getSequenceNumber(), is(greaterThanOrEqualTo(0xfffffffeL)));
    }

    @Test
    void testPaymentFromCoins() {
        Outpoint coin0 = fundNewAddress(Coin.valueOf(21_000));
        Outpoint coin1 = fundNewAddress(Coin.valueOf(21_000));

        Tx tx = createUnsigned(Payment.to(newAddress(), TxoValue.of(2_100L))
                .withFromCoins(List.of(coin1)));

        assertThat(tx.getInputs(), hasSize(1));
        assertThat(outpointOf(tx.getInputs().getFirst()), is(coin1));
        assertThat(outpointOf(tx.getInputs().getFirst()), is(not(coin0)));
    }

    @Test
    void testPaymentFromAddress() {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));
        String fromAddress = addressOf(coin);
        fundNewAddress(Coin.valueOf(21_000));

        // more than a single coin of the address holds: electrum must not add coins of other addresses
        Tx tx = createUnsigned(Payment.allTo(newAddress())
                .withFromAddress(fromAddress));

        assertThat(tx.getInputs(), hasSize(1));
        assertThat(tx.getInputs().getFirst().getAddress(), is(Optional.of(fromAddress)));
        assertThat(tx.getOutputs(), hasSize(1));
    }

    @Test
    void testPaymentChangeAddress() {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));
        String destination = newAddress();
        String changeAddress = newAddress();

        Tx tx = createUnsigned(Payment.to(destination, TxoValue.of(2_100L))
                .withFromCoins(List.of(coin))
                .withFee(TxoValue.of(1_000L))
                .withChangeAddress(changeAddress));

        assertThat(tx.getOutputs(), hasSize(2));
        assertThat(outputValue(tx, destination), is(2_100L));
        assertThat(outputValue(tx, changeAddress), is(21_000L - 2_100L - 1_000L));
    }

    @Test
    void testPaymentFeeRate() throws Exception {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));
        long satPerKvbyte = 12_345L;

        // electrum rounds change to the trailing zeros of the amount and adds the rest to the fee: avoid zeros
        RawTx rawTx = sut.wallet(defaultWalletParams).createTransaction(Payment.to(newAddress(), TxoValue.of(2_101L))
                        .withFromCoins(List.of(coin))
                        .withFeeRate(satPerKvbyte));
        assertThat(rawTx.isUnsigned(), is(false));

        Tx tx = sut.getDeserializedTransaction(rawTx);
        long fee = 21_000L - tx.getOutputs().stream().mapToLong(it -> it.getValue().getValue()).sum();
        int vsize = Transaction.read(ByteBuffer.wrap(
                HexFormat.of().parseHex(rawTx.getHex()))).getVsize();

        // electrum estimates the size before signing: allow a deviation of 2 vbytes
        double expectedFee = satPerKvbyte * vsize / 1_000d;
        assertThat((double) fee, is(closeTo(expectedFee, 2 * satPerKvbyte / 1_000d + 1)));
    }

    @Test
    void testPaymentAddTransaction() throws Exception {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));

        RawTx notAdded = sut.wallet(defaultWalletParams).createTransaction(Payment.to(newAddress(), TxoValue.of(2_100L))
                        .withFromCoins(List.of(coin)));
        assertThrows(ElectrumRpcException.class,
                () -> sut.wallet(defaultWalletParams).getRawTransaction(txidOf(notAdded)));

        RawTx added = sut.wallet(defaultWalletParams).createTransaction(Payment.to(newAddress(), TxoValue.of(2_100L))
                        .withFromCoins(List.of(coin))
                        .withAddTransaction(true));
        RawTx fromWallet = sut.wallet(defaultWalletParams).getRawTransaction(txidOf(added));
        assertThat(fromWallet.getHex(), is(added.getHex()));
    }

    @Test
    void testListAddressFilters() {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));
        String funded = addressOf(coin);
        String unused = sut.wallet(defaultWalletParams).getUnusedAddress().orElseThrow();
        ElectrumWallet wallet = sut.wallet(defaultWalletParams);

        List<String> all = wallet.listAddresses();
        List<String> receiving = wallet.listAddresses(ListAddressParams.builder().receiving(true).build());
        List<String> change = wallet.listAddresses(ListAddressParams.builder().change(true).build());
        List<String> fundedOnly = wallet.listAddresses(ListAddressParams.builder().funded(true).build());
        List<String> unusedOnly = wallet.listAddresses(ListAddressParams.builder().unused(true).build());

        assertThat(receiving, hasItems(funded, unused));
        assertThat(change, not(hasItem(funded)));
        assertThat(change, is(not(empty())));
        assertThat(receiving.size() + change.size(), is(all.size()));

        assertThat(fundedOnly, hasItem(funded));
        assertThat(fundedOnly, not(hasItem(unused)));
        assertThat(unusedOnly, hasItem(unused));
        assertThat(unusedOnly, not(hasItem(funded)));
    }

    @Test
    void testFreezeAddress() {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));
        String address = addressOf(coin);
        ElectrumWallet wallet = sut.wallet(defaultWalletParams);
        ListAddressParams frozenOnly = ListAddressParams.builder().frozen(true).build();

        assertThat(wallet.freezeAddress(address), is(true));
        try {
            assertThat(wallet.listAddresses(frozenOnly), hasItem(address));
            ElectrumRpcException e = assertThrows(ElectrumRpcException.class,
                    () -> createUnsigned(Payment.allTo(newAddress()).withFromAddress(address)));
            assertThat(e.getDaemonException().orElseThrow(), startsWith("NotEnoughFunds"));
        } finally {
            assertThat(wallet.unfreezeAddress(address), is(true));
        }
        assertThat(wallet.listAddresses(frozenOnly), not(hasItem(address)));
        assertThat(createUnsigned(Payment.allTo(newAddress()).withFromAddress(address)).getInputs(), hasSize(1));
    }

    @Test
    void testFreezeCoin() {
        Outpoint coin = fundNewAddress(Coin.valueOf(21_000));
        ElectrumWallet wallet = sut.wallet(defaultWalletParams);

        assertThat(wallet.freezeCoin(coin), is(true));
        try {
            ElectrumRpcException e = assertThrows(ElectrumRpcException.class,
                    () -> createUnsigned(Payment.allTo(newAddress()).withFromCoins(List.of(coin))));
            assertThat(e.getDaemonException().orElseThrow(), startsWith("NotEnoughFunds"));
        } finally {
            assertThat(wallet.unfreezeCoin(coin), is(true));
        }
        assertThat(createUnsigned(Payment.allTo(newAddress()).withFromCoins(List.of(coin))).getInputs(), hasSize(1));
    }

    private Tx createUnsigned(Payment payment) {
        RawTx rawTx = sut.wallet(defaultWalletParams).createUnsignedTransaction(payment);
        assertThat(rawTx.isUnsigned(), is(true));
        return sut.getDeserializedTransaction(rawTx);
    }

    private String newAddress() {
        return sut.wallet(defaultWalletParams).createNewAddress();
    }

    /**
     * Fund a new address of the wallet and return the created coin.
     */
    private Outpoint fundNewAddress(Coin amount) {
        String address = newAddress();
        Sha256Hash txHash = electrumRegtestFaucet.requestBitcoin(
                () -> Address.fromString(RegTestParams.get(), address),
                amount
        ).block(Duration.ofSeconds(90));
        assertThat(txHash, is(notNullValue()));
        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        return Flux.interval(Duration.ofMillis(100))
                .map(it -> sut.wallet(defaultWalletParams).getUtxos().getUtxos())
                .flatMapIterable(it -> it)
                .filter(it -> it.getTxHash().equals(txHash.toString()))
                .filter(it -> it.getAddress().map(address::equals).orElse(false))
                .map(Utxo::getOutpoint)
                .blockFirst(Duration.ofSeconds(30));
    }

    private String addressOf(Outpoint coin) {
        return sut.wallet(defaultWalletParams).getUtxos().getUtxos().stream()
                .filter(it -> it.getOutpoint().equals(coin))
                .findFirst()
                .flatMap(Utxo::getAddress)
                .orElseThrow();
    }

    private static Outpoint outpointOf(Tx.TxInput input) {
        return Outpoint.of(input.getTxHash(), Math.toIntExact(input.getOutputIndex()));
    }

    private static long outputValue(Tx tx, String address) {
        return tx.getOutputs().stream()
                .filter(it -> it.getAddress().map(address::equals).orElse(false))
                .mapToLong(it -> it.getValue().getValue())
                .sum();
    }

    private static String txidOf(RawTx rawTx) {
        return Transaction.read(ByteBuffer.wrap(
                HexFormat.of().parseHex(rawTx.getHex()))).getTxId().toString();
    }
}
