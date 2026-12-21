package org.tbk.electrum;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.electrum.model.*;
import org.tbk.spring.testcontainer.electrumd.ElectrumDaemonContainer;
import org.tbk.spring.testcontainer.electrumx.ElectrumxContainer;
import org.tbk.spring.testcontainer.test.MoreTestcontainerTestUtil;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@Slf4j
@SpringBootTest
@ActiveProfiles("test")
class ElectrumDaemonClientContainerTest {

    private static final String WALLETS_DIR = "/home/electrum/.electrum/regtest/wallets/";

    // seed and first address of "default_wallet"
    private static final String DEFAULT_SEED = "truth fever mom transfer steak immense lake jacket glide bring fancy electric";
    private static final String firstAddress = "bcrt1q0xtrupsjmqr7u7xz4meufd3a8pt6v553m8nmvz";

    // an address not controlled by wallet (taken from "second_wallet")
    private static final String addressNotControlledByWallet = "bcrt1q4m4fds2rdtgde67ws5aema2a2wqvv7uzyxqc4j";

    @SpringBootApplication(proxyBeanMethods = false)
    public static class ElectrumDaemonContainerTestApplication {

        public static void main(String[] args) {
            new SpringApplicationBuilder()
                    .sources(ElectrumDaemonContainerTestApplication.class)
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

    @Autowired(required = false)
    private ElectrumDaemonContainer<?> electrumDaemonContainer;

    @Autowired(required = false)
    private ElectrumxContainer<?> electrumxContainer;

    @Autowired(required = false)
    private ElectrumDaemon sut;

    @Autowired(required = false)
    private WalletParams defaultWalletParams;

    @BeforeEach
    void tryLoadWallet() {
        try {
            log.trace("Load default wallet before test case");
            sut.wallet(defaultWalletParams).load();
        } catch (Exception e) {
            log.warn("Could not load default wallet");
        }
    }

    @Test
    void contextLoads() {
        assertThat(sut, is(notNullValue()));
        assertThat(defaultWalletParams, is(notNullValue()));
        assertThat(electrumDaemonContainer, is(notNullValue()));
        assertThat("electrum daemon container is running", electrumDaemonContainer.isRunning(), is(true));

        assertThat(electrumxContainer, is(notNullValue()));
        assertThat("electrumx container is running", electrumxContainer.isRunning(), is(true));

        Boolean ranForMinimumDuration = MoreTestcontainerTestUtil.ranForMinimumDuration(electrumDaemonContainer).block();
        assertThat("container ran for the minimum amount of time to be considered healthy", ranForMinimumDuration, is(true));
    }

    @Test
    void testGetInfo() throws Exception {
        assertThat(sut.awaitServerConnection(Duration.ofSeconds(10)), is(true));

        DaemonInfo infoResponse = sut.getInfo();

        assertThat(infoResponse.getNetwork(), is("regtest"));
        assertThat(infoResponse.getPath(), is(not(emptyOrNullString())));
        assertThat(infoResponse.getServer(), is(not(emptyOrNullString())));
        assertThat(infoResponse.getBlockchainHeight(), is(greaterThanOrEqualTo(-1)));
        assertThat(infoResponse.getServerHeight(), is(greaterThanOrEqualTo(-1)));
        assertThat(infoResponse.getSpvNodes(), is(greaterThanOrEqualTo(0)));
        assertThat(infoResponse.isConnected(), is(true));
        assertThat(infoResponse.isAutoConnect(), is(false));
        assertThat(infoResponse.getVersion(), is(not(emptyOrNullString())));
    }

    @Test
    void testGetFeerate() {
        Feerate feerate = sut.getFeerate();

        assertThat(feerate.getPolicy(), is(startsWith("eta:")));
        assertThat(feerate.getSatPerVbyte().longValue(), is(greaterThan(0L)));
    }

    @Test
    void testListConfig() {
        List<String> result = sut.listConfigKeys();

        assertThat(result, is(notNullValue()));
        assertThat(result, hasItem("rpchost"));
        assertThat(result, hasItem("offline"));
        assertThat(result, hasItem("server"));
        assertThat(result, hasItem("oneserver"));
        assertThat(result, hasItem("auto_connect"));
        assertThat(result, hasItem("fee_policy.default"));
        assertThat(result, hasItem("check_updates"));
    }

    @Test
    void testGetConfig() {
        Optional<Object> raw = sut.getConfig(ConfigKey.log_to_file);
        assertThat(raw.isPresent(), is(true));

        boolean value = raw.map(it -> Boolean.parseBoolean(it.toString())).orElse(false);
        assertThat(value, is(true));
    }

    @Test
    void testGetConfigError() {
        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            Optional<Object> ignoredOnPurpose = sut.getConfig("non_existing_config_key");
        });

        ElectrumRpcException error = e;
        assertThat(error.getMessage(), is("internal error while executing RPC"));
        assertThat(error.getDaemonException().orElseThrow(), is("KeyError(\"No ConfigVar with key='non_existing_config_key'\")"));
        assertThat(error.getCode(), is(2));
    }

    @Test
    void testSetConfig() {
        boolean value0 = sut.getConfig(ConfigKey.network_offline)
                .map(it -> Boolean.parseBoolean(it.toString()))
                .orElse(true);
        assertThat(value0, is(false));

        try {
            sut.setConfig(ConfigKey.network_offline, String.valueOf(!value0));

            boolean value1 = sut.getConfig(ConfigKey.network_offline)
                    .map(it -> Boolean.parseBoolean(it.toString()))
                    .orElse(false);
            assertThat(value1, is(true));
        } finally {
            sut.unsetConfig(ConfigKey.network_offline);
        }
    }

    @Test
    void testUnsetConfig() {
        String value0 = sut.getConfig(ConfigKey.fee_policy_default)
                .map(Object::toString)
                .orElse(null);

        String newValue = "eta:42";
        try {
            sut.setConfig(ConfigKey.fee_policy_default, newValue);

            String value1 = sut.getConfig(ConfigKey.fee_policy_default)
                    .map(Object::toString)
                    .orElseThrow();
            assertThat("value has been successfully applied", value1, is(newValue));
        } finally {
            sut.unsetConfig(ConfigKey.fee_policy_default);
        }

        String value2 = sut.getConfig(ConfigKey.fee_policy_default)
                .map(Object::toString)
                .orElse(null);
        assertThat("value has been reset to previous/default", value2, is(value0 == null ? nullValue() : value0));
    }

    @Test
    void testChangeGapLimit() {
        withRestoredWallet(wallet -> {
            ListAddressParams receiving = ListAddressParams.builder().receiving(true).build();
            int before = wallet.listAddresses(receiving).size();

            assertThat(wallet.changeGapLimit(before + 10), is(true));

            Awaitility.await().atMost(Duration.ofSeconds(10))
                    .until(() -> wallet.listAddresses(receiving).size(), is(before + 10));
        });
    }

    @Test
    void testGetMinAcceptableGap() throws Exception {
        // needs a synchronized wallet
        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        // no used address: see ElectrumDaemonClientContainerWithFundsTest for a wallet with a gap
        assertThat(sut.wallet(defaultWalletParams).getMinAcceptableGap(), is(1));
    }

    @Test
    void testMakeSeed0() {
        Seed result = sut.createMnemonicSeed();

        assertThat(result.getWords(), hasSize(12));
    }

    @Test
    void testMakeSeed1() {
        Seed result = sut.createMnemonicSeed(MakeSeedParams.builder()
                .language("english")
                .seedType("standard")
                .nbits(256)
                .build());

        assertThat(result.getWords(), hasSize(24));
    }

    @Test
    void testMakeSeed2() {
        Seed result = sut.createMnemonicSeed(MakeSeedParams.builder()
                .language("english")
                .seedType("segwit")
                .nbits(128 + 64)
                .build());

        assertThat(result.getWords(), hasSize(18));
    }

    @Test
    void testCreateWalletSuccess() {
        String name = uniqueName("new_wallet");

        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath(name)
                .build());

        assertThat(wallet.getPath(), is(WALLETS_DIR + name));
        assertThat(wallet.getSeed().getWords(), hasSize(12));
    }

    @Test
    void testCreateWalletAndGetSeedSuccess() {
        String name = uniqueName("new_wallet_and_get_seed");

        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath(name)
                .build());

        assertThat(wallet.getPath(), is(WALLETS_DIR + name));
        assertThat(wallet.getSeed().getWords(), hasSize(12));

        try {
            sut.wallet(wallet.getPath()).load();

            Seed result = sut.wallet(wallet.getPath()).getMnemonicSeed();
            assertThat(result.getPhrase(), is(wallet.getSeed().getPhrase()));
        } finally {
            Boolean closed = sut.wallet(wallet.getPath()).unload();
            assertThat(closed, is(true));
        }
    }

    @Test
    void testCreateAndLoadEncryptedWalletSuccess() {
        String name = uniqueName("new_wallet_encrypted");

        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath(name)
                .encryptFile(true)
                .password("correcthorsebatterystaple")
                .build());

        assertThat(wallet.getPath(), is(WALLETS_DIR + name));
        assertThat(wallet.getSeed().getWords(), hasSize(12));

        try {
            sut.wallet(wallet.getPath(), "correcthorsebatterystaple").load();
        } finally {
            Boolean closed = sut.wallet(wallet.getPath()).unload();
            assertThat(closed, is(true));
        }
    }

    @Test
    void testCreateAndLoadEncryptedWalletError() {
        String name = uniqueName("new_wallet_encrypted_and_load");

        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath(name)
                .encryptFile(true)
                .password("correcthorsebatterystaple")
                .build());

        assertThat(wallet.getPath(), is(WALLETS_DIR + name));

        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            sut.wallet(wallet.getPath(), "wrong_password").load();
        });

        // error might be provided more dev friendly in upcoming releases, so this test case fail with future versions
        // but better this than nothing to check against
        assertThat(e.getMessage(), is("internal error while executing RPC"));
        assertThat(e.getDaemonException().orElseThrow(), is("InvalidPassword()"));
    }

    @Test
    void testCreateWalletError() {
        String name = uniqueName("new_wallet_error");

        Wallet ignoreOnPurpose = sut.createWallet(CreateParams.builder()
                .walletPath(name)
                .build());

        assertThat(ignoreOnPurpose.getPath(), is(WALLETS_DIR + name));

        // try creating the wallet again should throw an error
        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            sut.createWallet(CreateParams.builder()
                    .walletPath(name)
                    .build());
        });

        assertThat(e.getMessage(), is("Remove the existing wallet first!"));
        assertThat(e.getCode(), is(1));
    }

    @Test
    void testRestoreWalletSuccess() {
        String name = uniqueName("restored_wallet");

        String restoredWalletPath = sut.restoreWallet(RestoreParams.builder()
                .text(DEFAULT_SEED)
                .walletPath(name)
                .build());
        assertThat(restoredWalletPath, is(WALLETS_DIR + name));

        try {
            sut.wallet(restoredWalletPath).load();
        } finally {
            Boolean closed = sut.wallet(restoredWalletPath).unload();
            assertThat(closed, is(true));
        }
    }

    @Test
    void testRestoreAndLoadEncryptedWalletSuccess() {
        String name = uniqueName("restored_wallet_encrypted");

        String restoredWalletPath = sut.restoreWallet(RestoreParams.builder()
                .text(DEFAULT_SEED)
                .walletPath(name)
                .encryptFile(true)
                .password("correcthorsebatterystaple")
                .build());
        assertThat(restoredWalletPath, is(WALLETS_DIR + name));

        try {
            sut.wallet(restoredWalletPath, "correcthorsebatterystaple").load();
        } finally {
            Boolean closed = sut.wallet(restoredWalletPath).unload();
            assertThat(closed, is(true));
        }
    }

    @Test
    void testUnlockWalletSuccess() {
        String name = uniqueName("unlock_wallet");

        String restoredWalletPath = sut.restoreWallet(RestoreParams.builder()
                .text(sut.createMnemonicSeed().getPhrase())
                .walletPath(name)
                .password("correcthorsebatterystaple")
                .build());

        assertThat(restoredWalletPath, is(WALLETS_DIR + name));

        try {
            sut.wallet(restoredWalletPath, "correcthorsebatterystaple").load();

            OpenWallet listWalletEntry0 = sut.listOpenWallets().stream()
                    .filter(it -> restoredWalletPath.equals(it.getPath()))
                    .findFirst()
                    .orElseThrow();
            assertThat(listWalletEntry0.isUnlocked(), is(false));

            sut.wallet(restoredWalletPath, "correcthorsebatterystaple").unlock();

            OpenWallet listWalletEntry1 = sut.listOpenWallets().stream()
                    .filter(it -> restoredWalletPath.equals(it.getPath()))
                    .findFirst()
                    .orElseThrow();
            assertThat(listWalletEntry1.isUnlocked(), is(true));
        } finally {
            Boolean closed = sut.wallet(restoredWalletPath).unload();
            assertThat(closed, is(true));
        }
    }

    @Test
    void testGetSeed() {
        Seed result = sut.wallet(defaultWalletParams).getMnemonicSeed();

        assertThat(result.getPhrase(), is(DEFAULT_SEED));
    }

    @Test
    void testListWallets() {
        List<OpenWallet> wallets = sut.listOpenWallets();
        assertThat(wallets, hasSize(greaterThanOrEqualTo(1)));

        OpenWallet listWalletEntry = wallets.stream()
                .filter(it -> it.getPath().equals(defaultWalletParams.getWalletPath()))
                .findFirst()
                .orElseThrow();

        assertThat("wallet is synchronized", listWalletEntry.isSynced(), either(is(true)).or(is(false)));
        assertThat("wallet is locked", listWalletEntry.isUnlocked(), is(true));
    }

    @Test
    void testLoadWallet() {
        sut.wallet(defaultWalletParams).load();
    }

    @Test
    void testLoadWalletError() {
        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            sut.wallet("/non/existing/wallet").load();
        });

        ElectrumRpcException error = e;
        assertThat(error.getMessage(), is("internal error while executing RPC"));
        assertThat(error.getCode(), is(2));
    }

    @Test
    void testCloseWallet() {
        String path = restoreDefaultSeed();
        sut.wallet(path).load();
        assertThat(sut.listOpenWallets().stream().map(OpenWallet::getPath).toList(), hasItem(path));

        assertThat(sut.wallet(path).unload(), is(true));

        assertThat(sut.listOpenWallets().stream().map(OpenWallet::getPath).toList(), not(hasItem(path)));
        assertThat(sut.wallet(path).unload(), is(false));
    }

    @Test
    void testCloseWalletError() {
        Boolean success = sut.wallet("/non/existing/wallet").unload();

        assertThat(success, is(false));
    }

    @Test
    void testOnchainHistory() {
        OnchainHistory history = sut.wallet(defaultWalletParams).getOnchainHistory();

        // the wallet has never been funded
        assertThat(history.getTransactions(), is(empty()));
    }

    @Test
    void testOnchainHistoryWithParamsHeight() {
        OnchainHistory history = sut.wallet(defaultWalletParams).getOnchainHistory(OnchainHistoryParams.builder()
                .fromHeight(0)
                .toHeight(Integer.MAX_VALUE)
                .build());

        assertThat(history.getTransactions(), is(empty()));
    }

    @Test
    void testOnchainHistoryWithParamsYear() {
        OnchainHistory history = sut.wallet(defaultWalletParams).getOnchainHistory(OnchainHistoryParams.builder()
                .year(LocalDate.now().getYear())
                .build());

        assertThat(history.getTransactions(), is(empty()));
    }

    @Test
    void testOnchainHistoryWithParamsError() {
        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            sut.wallet(defaultWalletParams).getOnchainHistory(OnchainHistoryParams.builder()
                    .year(LocalDate.now().getYear())
                    .fromHeight(0)
                    .toHeight(Integer.MAX_VALUE)
                    .build());
        });

        ElectrumRpcException error = e;
        assertThat(error.getMessage(), is("timestamp and block height based filtering cannot be used together"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testOnchainCapitalGains() {
        OnchainSummary summary = sut.wallet(defaultWalletParams).getOnchainCapitalGains();

        assertThat(summary.getStartBalance().isZero(), is(true));
        assertThat(summary.getEndBalance().isZero(), is(true));
        assertThat(summary.getIncoming().isZero(), is(true));
        assertThat(summary.getOutgoing().isZero(), is(true));
    }

    @Test
    void testWalletSynchronized() throws ExecutionException, InterruptedException, TimeoutException {
        boolean walletSynchronized0 = sut.wallet(defaultWalletParams).isSynchronized();
        assertThat(walletSynchronized0, either(is(true)).or(is(false)));

        assertThat(sut.wallet(defaultWalletParams).awaitSynchronization(Duration.ofSeconds(30)), is(true));

        boolean walletSynchronized1 = sut.wallet(defaultWalletParams).isSynchronized();
        assertThat("wallet is synchronized", walletSynchronized1, is(true));
    }

    @Test
    void testWalletSynchronizedError() {
        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            sut.wallet("/non/existing/wallet").isSynchronized();
        });

        ElectrumRpcException error = e;
        assertThat(error.getMessage(), is("wallet not loaded"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testOwnerOfAddress() {
        Boolean ownerOfAddress = sut.wallet(defaultWalletParams).isOwnerOfAddress(firstAddress);
        assertThat("address is controlled by wallet", ownerOfAddress, is(true));

        Boolean ownerOfAddress2 = sut.wallet(defaultWalletParams).isOwnerOfAddress(addressNotControlledByWallet);
        assertThat("address is not controlled by wallet", ownerOfAddress2, is(false));
    }

    @Test
    void testGetUnusedAddress() {
        Optional<String> unusedAddressOrEmpty = this.sut.wallet(defaultWalletParams).getUnusedAddress();
        String unusedAddress = unusedAddressOrEmpty.orElseThrow();

        assertThat(unusedAddress, startsWith("bcrt1"));
    }

    @Test
    void testGetPublicKeys() {
        List<String> publicKeys = this.sut.wallet(defaultWalletParams).getPublicKeys(firstAddress);
        String firstPublicKey = publicKeys.stream().findFirst()
                .orElseThrow(IllegalStateException::new);

        assertThat(firstPublicKey, is("02595181ef386bf74a43efcb03b34b5843acdd1883c78393d933903e8d2e4baf1c"));
    }

    @Test
    void testListAddresses() {
        List<String> addresses = sut.wallet(defaultWalletParams).listAddresses();

        assertThat(addresses, hasSize(greaterThan(0)));
        assertThat(addresses, hasItem(firstAddress));
    }

    @Test
    void testListAddressesWithBalance() {
        List<AddressWithBalance> addresses = sut.wallet(defaultWalletParams).listAddressesWithBalance(ListAddressParams.all());

        assertThat(addresses, hasSize(greaterThan(0)));

        AddressWithBalance addressWithBalance = addresses.stream()
                .filter(it -> firstAddress.equals(it.getAddress()))
                .findFirst()
                .orElseThrow();
        assertThat(addressWithBalance.getBalance(), is(TxoValue.zero()));
    }

    @Test
    void testGetUtxos() {
        Utxos utxos = sut.wallet(defaultWalletParams).getUtxos();
        assertThat(utxos.isEmpty(), is(true));
    }

    @Test
    void testSetLabel() {
        withRestoredWallet(wallet -> {
            List<AddressWithBalance> labeled0 = wallet.listAddressesWithBalance(ListAddressParams.all()).stream()
                    .filter(it -> it.getLabel().isPresent())
                    .toList();
            assertThat(labeled0, hasSize(0));

            wallet.setLabel(firstAddress, "label0");

            List<AddressWithBalance> labeled1 = wallet.listAddressesWithBalance(ListAddressParams.all()).stream()
                    .filter(it -> it.getLabel().isPresent())
                    .toList();
            assertThat(labeled1, hasSize(1));
            assertThat(labeled1.getFirst().getAddress(), is(firstAddress));
            assertThat(labeled1.getFirst().getLabel().orElseThrow(), is("label0"));
        });
    }

    @Test
    void testGetBalance() {
        Balance balance = sut.wallet(defaultWalletParams).getBalance();

        // the wallet has never been funded - funded balances: see ElectrumDaemonClientContainerWithFundsTest
        assertThat(balance, is(Balance.zero()));
    }

    @Test
    void testGetBalanceError() {
        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            sut.wallet("/non/existing/wallet").getBalance();
        });

        ElectrumRpcException error = e;
        assertThat(error.getMessage(), is("wallet not loaded"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testGetBalanceErrorWalletNotLoaded() {
        String path = restoreDefaultSeed();

        ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class, () -> sut.wallet(path).getBalance());

        assertThat(e.getMessage(), is("wallet not loaded"));
        assertThat(e.getCode(), is(1));
    }

    @Test
    void testSignAndVerifyMessage() {
        String address = firstAddress;
        String randomMessage = RandomStringUtils.insecure().nextAlphanumeric(127);

        String signedMessage = sut.wallet(defaultWalletParams).signMessage(address, randomMessage);

        Boolean valid = sut.verifyMessage(address, signedMessage, randomMessage);
        assertThat(valid, is(true));

        Boolean valid2 = sut.verifyMessage(address, signedMessage, "21" + randomMessage);
        assertThat(valid2, is(false));

        String newAddress = sut.wallet(defaultWalletParams).createNewAddress();
        Boolean valid3 = sut.verifyMessage(newAddress, signedMessage, randomMessage);
        assertThat(valid3, is(false));

        Boolean valid4 = sut.verifyMessage(addressNotControlledByWallet, signedMessage, randomMessage);
        assertThat(valid4, is(false));
    }

    @Test
    void testSignAndVerifyMessageWithWhitespaces() {
        String address = sut.wallet(defaultWalletParams).createNewAddress();
        String message = "A message with whitespaces.";

        String signedMessage = sut.wallet(defaultWalletParams).signMessage(address, message);

        Boolean valid = sut.verifyMessage(address, signedMessage, message);
        assertThat(valid, is(true));
    }

    @Test
    void testSignMessageWithNonDefaultWallet() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath(uniqueName("sign_message"))
                .build());

        try {
            sut.wallet(wallet.getPath()).load();
            String address = sut.wallet(wallet.getPath()).createNewAddress();
            assertThat(sut.wallet(defaultWalletParams).isOwnerOfAddress(address), is(false));

            String signedMessage = sut.wallet(wallet.getPath()).signMessage(address, "message");

            assertThat(sut.verifyMessage(address, signedMessage, "message"), is(true));
        } finally {
            sut.wallet(wallet.getPath()).unload();
        }
    }

    @Test
    void testSetLabelWithQuotesAndUnicode() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath(uniqueName("label"))
                .build());

        try {
            sut.wallet(wallet.getPath()).load();
            String address = sut.wallet(wallet.getPath()).createNewAddress();
            // electrum replaces newlines with spaces
            String label = "it's \"quoted\" \\ ünïcödé ₿";

            sut.wallet(wallet.getPath()).setLabel(address, label);

            AddressWithBalance result = sut.wallet(wallet.getPath()).listAddressesWithBalance(ListAddressParams.all()).stream()
                    .filter(it -> address.equals(it.getAddress()))
                    .findFirst()
                    .orElseThrow();
            assertThat(result.getLabel().orElseThrow(), is(label));
        } finally {
            sut.wallet(wallet.getPath()).unload();
        }
    }

    @Test
    void testWatchOnlyWalletCannotSign() {
        String path = sut.restoreWallet(RestoreParams.builder()
                .text(firstAddress)
                .walletPath(uniqueName("watch_only"))
                .build());
        ElectrumWallet wallet = sut.wallet(path);
        wallet.load();
        try {
            assertThat(wallet.isOwnerOfAddress(firstAddress), is(true));

            ElectrumRpcException e = Assertions.assertThrows(ElectrumRpcException.class,
                    () -> wallet.signMessage(firstAddress, "message"));
            assertThat(e.getCode(), is(1));
            assertThat(e.getMessage(), is("This is a watching-only wallet."));
        } finally {
            wallet.unload();
        }
    }

    @Test
    void testEncryptAndDecryptMessage() {
        List<String> publicKeys = this.sut.wallet(defaultWalletParams).getPublicKeys(firstAddress);
        String firstPublicKey = publicKeys.stream()
                .findFirst().orElseThrow(IllegalStateException::new);

        String message = RandomStringUtils.insecure().nextAlphanumeric(255);
        String encryptedMessage = this.sut.encryptMessage(firstPublicKey, message);

        assertThat(encryptedMessage, is(not(emptyOrNullString())));

        String decryptedMessage = this.sut.wallet(defaultWalletParams).decryptMessage(firstPublicKey, encryptedMessage);
        assertThat(decryptedMessage, is(message));
    }

    @Test
    void testDaemonVersion() {
        Version version = sut.daemonVersion();

        assertThat(version.getVersion(), is(sut.getInfo().getVersion()));
        assertThat(version.getVersion(), matchesPattern("\\d+\\.\\d+\\.\\d+"));
    }

    @Test
    void testDaemonVersionInfo() {
        Map<String, String> versionInfo = sut.daemonVersionInfo();

        assertThat(versionInfo, hasEntry("electrum.version", sut.daemonVersion().getVersion()));
        assertThat(versionInfo, hasKey("python.version"));
    }

    @Test
    void testValidateAddress() {
        assertThat(sut.isValidAddress(firstAddress), is(true));
        assertThat(sut.isValidAddress(addressNotControlledByWallet), is(true));
        assertThat(sut.isValidAddress("invalid_address"), is(false));
    }

    @Test
    void testAddRequest0() {
        withRestoredWallet(wallet -> {
            PaymentRequest result = wallet.addRequest(AddRequestParams.builder()
                    .amount(TxoValue.of(21_000))
                    .build());
            assertThat(result, is(notNullValue()));
            assertThat(result.getAmount(), is(Optional.of(TxoValue.of(21_000))));
            assertThat(result.getMessage(), is(""));
            assertThat(result.getId(), is(not(emptyOrNullString())));
            assertThat(result.getExpiry(), is(Duration.ofHours(1)));
            assertThat(result.getTimestamp().isAfter(Instant.EPOCH), is(true));
            assertThat(result.getStatus(), is(0));
            assertThat(result.getStatusMessage(), is("Expires in about 1 hour"));
            assertThat(wallet.isOwnerOfAddress(result.getAddress()), is(true));
        });
    }

    @Test
    void testAddRequest1ZeroAmount() {
        withRestoredWallet(wallet -> {
            PaymentRequest result = wallet.addRequest(AddRequestParams.builder()
                    .amount(TxoValue.of(0))
                    .build());
            assertThat(result, is(notNullValue()));
            assertThat(result.getAmount(), is(Optional.empty()));
        });
    }

    @Test
    void testAddRequest2Expired() {
        withRestoredWallet(wallet -> {
            PaymentRequest result = wallet.addRequest(AddRequestParams.builder()
                    .amount(TxoValue.of(21_000))
                    .expiry(Duration.ofSeconds(1).negated())
                    .build());
            assertThat(result, is(notNullValue()));
            assertThat(result.getExpiry(), is(Duration.ofSeconds(-1)));
            assertThat(result.getStatus(), is(1));
            assertThat(result.getStatusMessage(), is("Expired"));
        });
    }

    @Test
    void testAddRequest3NeverExpire() {
        withRestoredWallet(wallet -> {
            PaymentRequest result = wallet.addRequest(AddRequestParams.builder()
                    .amount(TxoValue.of(21_000))
                    .expiry(Duration.ZERO)
                    .build());
            assertThat(result, is(notNullValue()));
            assertThat(result.getAmount(), is(Optional.of(TxoValue.of(21_000))));
            assertThat(result.getExpiry(), is(Duration.ZERO));
            assertThat(result.getStatusMessage(), is("Unpaid"));
        });
    }

    @Test
    void testPaytoErrorNotEnoughFunds() {
        String address = sut.wallet(defaultWalletParams).createNewAddress();

        ElectrumRpcException exception = Assertions.assertThrows(ElectrumRpcException.class, () -> {
            RawTx ignoredOnPurpose = sut.wallet(defaultWalletParams).createTransaction(Payment.to(address, TxoValue.of(2_100L))
                            .withChangeAddress(address)
                            .withFee(TxoValue.of(2_100L))
                            .withAddTransaction(true));
        });
        ElectrumRpcException error = exception;
        assertThat(error.getCode(), is(2));
        assertThat(error.getMessage(), is(equalToIgnoringCase("internal error while executing RPC")));
        assertThat(error.getDaemonException().orElseThrow(), startsWith("NotEnoughFunds"));
    }

    private static String uniqueName(String prefix) {
        return prefix + "_" + RandomStringUtils.insecure().nextAlphanumeric(8);
    }

    /**
     * Restore the seed of "default_wallet" at a new path, so tests can change it.
     */
    private String restoreDefaultSeed() {
        return sut.restoreWallet(RestoreParams.builder()
                .text(DEFAULT_SEED)
                .walletPath(uniqueName("restored"))
                .build());
    }

    private void withRestoredWallet(Consumer<ElectrumWallet> test) {
        ElectrumWallet wallet = sut.wallet(restoreDefaultSeed());
        wallet.load();
        try {
            test.accept(wallet);
        } finally {
            wallet.unload();
        }
    }
}
