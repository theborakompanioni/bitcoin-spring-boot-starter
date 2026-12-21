package org.tbk.electrum;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.arteam.simplejsonrpc.client.exception.JsonRpcException;
import com.github.arteam.simplejsonrpc.core.domain.ErrorMessage;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.bitcoinj.base.Coin;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.electrum.common.ListAddressParams;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.model.*;
import org.tbk.electrum.rpc.command.*;
import org.tbk.spring.testcontainer.electrumd.ElectrumDaemonContainer;
import org.tbk.spring.testcontainer.electrumx.ElectrumxContainer;
import org.tbk.spring.testcontainer.test.MoreTestcontainerTestUtil;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@Slf4j
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElectrumDaemonClientContainerTest {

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
    private ElectrumClient sut;

    @Autowired(required = false)
    private WalletParams defaultWalletParams;

    @BeforeEach
    void tryLoadWallet() {
        try {
            log.trace("Load default wallet before test case");
            sut.loadWallet(defaultWalletParams.getWalletPath(), defaultWalletParams.getPassword().orElse(null));
        } catch (Exception e) {
            log.warn("Could not load default wallet");
        }
    }

    @Test
    @Order(1)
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
        sut.waitForServerConnection().get(10, TimeUnit.SECONDS);

        GetInfoResponse infoResponse = sut.getInfo();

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
        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            Optional<Object> ignoredOnPurpose = sut.getConfig("non_existing_config_key");
        });

        ErrorMessage error = e.getErrorMessage();
        assertThat(error.getMessage(), is("internal error while executing RPC"));
        assertThat(error.getData().get("exception").asText(), is("KeyError(\"No ConfigVar with key='non_existing_config_key'\")"));
        assertThat(error.getCode(), is(2));
    }

    @Test
    void testSetConfig() {
        boolean value0 = sut.getConfig(ConfigKey.network_offline)
                .map(it -> Boolean.parseBoolean(it.toString()))
                .orElse(true);
        assertThat(value0, is(false));

        sut.setConfig(ConfigKey.network_offline, String.valueOf(!value0));

        boolean value1 = sut.getConfig(ConfigKey.network_offline)
                .map(it -> Boolean.parseBoolean(it.toString()))
                .orElse(false);
        assertThat(value1, is(true));

        sut.unsetConfig(ConfigKey.network_offline);
    }

    @Test
    void testUnsetConfig() {
        String value0 = sut.getConfig(ConfigKey.fee_policy_default)
                .map(Object::toString)
                .orElse(null);

        String newValue = "eta:42";
        sut.setConfig(ConfigKey.fee_policy_default, newValue);

        String value1 = sut.getConfig(ConfigKey.fee_policy_default)
                .map(Object::toString)
                .orElseThrow();
        assertThat("value has been successfully applied", value1, is(newValue));

        sut.unsetConfig(ConfigKey.fee_policy_default);

        String value2 = sut.getConfig(ConfigKey.fee_policy_default)
                .map(Object::toString)
                .orElse(null);
        assertThat("value has been reset to previous/default", value2, is(value0 == null ? nullValue() : value0));
    }

    @Test
    void testChangeGapLimit() {
        boolean success = sut.changeGapLimit(10, defaultWalletParams.getWalletPath());
        assertThat(success, is(true));
    }

    @Test
    void testGetMinAcceptableGap() throws Exception {
        // needs a synchronized wallet
        sut.waitForWalletSynchronization(defaultWalletParams.getWalletPath()).get(30, TimeUnit.SECONDS);

        int value = sut.getMinAcceptableGap(null);
        assertThat(value, is(greaterThanOrEqualTo(1)));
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
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("new_wallet")
                .build());

        assertThat(wallet.getPath(), is("/home/electrum/.electrum/regtest/wallets/new_wallet"));
        assertThat(wallet.getSeed().getWords(), hasSize(12));
    }

    @Test
    void testCreateWalletAndGetSeedSuccess() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("new_wallet_and_get_seed")
                .build());

        assertThat(wallet.getPath(), is("/home/electrum/.electrum/regtest/wallets/new_wallet_and_get_seed"));
        assertThat(wallet.getSeed().getWords(), hasSize(12));

        try {
            sut.loadWallet(wallet.getPath(), null);

            Seed result = sut.getMnemonicSeed(wallet.getPath(), null);
            assertThat(result.getPhrase(), is(wallet.getSeed().getPhrase()));
        } finally {
            Boolean closed = sut.closeWallet(wallet.getPath());
            assertThat(closed, is(true));
        }
    }

    @Test
    void testCreateAndLoadEncryptedWalletSuccess() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("new_wallet_encrypted")
                .encryptFile(true)
                .password("correcthorsebatterystaple")
                .build());

        assertThat(wallet.getPath(), is("/home/electrum/.electrum/regtest/wallets/new_wallet_encrypted"));
        assertThat(wallet.getSeed().getWords(), hasSize(12));

        try {
            sut.loadWallet(wallet.getPath(), "correcthorsebatterystaple");
        } finally {
            Boolean closed = sut.closeWallet(wallet.getPath());
            assertThat(closed, is(true));
        }
    }

    @Test
    void testCreateAndLoadEncryptedWalletError() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("new_wallet_encrypted_and_load")
                .encryptFile(true)
                .password("correcthorsebatterystaple")
                .build());

        assertThat(wallet.getPath(), is("/home/electrum/.electrum/regtest/wallets/new_wallet_encrypted_and_load"));

        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            sut.loadWallet(wallet.getPath(), "wrong_password");
        });

        // error might be provided more dev friendly in upcoming releases, so this test case fail with future versions
        // but better this than nothing to check against
        assertThat(e.getErrorMessage().getMessage(), is("internal error while executing RPC"));
        assertThat(e.getErrorMessage().getData().get("exception").asText(), is("InvalidPassword()"));
    }

    @Test
    void testCreateWalletError() {
        Wallet ignoreOnPurpose = sut.createWallet(CreateParams.builder()
                .walletPath("new_wallet_error")
                .build());

        assertThat(ignoreOnPurpose.getPath(), is("/home/electrum/.electrum/regtest/wallets/new_wallet_error"));

        // try creating the wallet again should throw an error
        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            sut.createWallet(CreateParams.builder()
                    .walletPath("new_wallet_error")
                    .build());
        });

        assertThat(e.getErrorMessage().getMessage(), is("Remove the existing wallet first!"));
        assertThat(e.getErrorMessage().getCode(), is(1));
    }

    @Test
    void testRestoreWalletSuccess() {
        RestoreResponse result = sut.restoreWallet(RestoreParams.builder()
                .text("truth fever mom transfer steak immense lake jacket glide bring fancy electric")
                .walletPath("restored_wallet")
                .build());

        assertThat(result.getMessage(), is("This wallet was restored offline. It may contain more addresses than displayed. Start a daemon and use load_wallet to sync its history."));
        assertThat(result.getPath(), is("/home/electrum/.electrum/regtest/wallets/restored_wallet"));

        try {
            sut.loadWallet(result.getPath(), null);
        } finally {
            Boolean closed = sut.closeWallet(result.getPath());
            assertThat(closed, is(true));
        }
    }

    @Test
    void testRestoreAndLoadEncryptedWalletSuccess() {
        RestoreResponse result = sut.restoreWallet(RestoreParams.builder()
                .text("truth fever mom transfer steak immense lake jacket glide bring fancy electric")
                .walletPath("restored_wallet_encrypted")
                .encryptFile(true)
                .password("correcthorsebatterystaple")
                .build());

        assertThat(result.getMessage(), is("This wallet was restored offline. It may contain more addresses than displayed. Start a daemon and use load_wallet to sync its history."));
        assertThat(result.getPath(), is("/home/electrum/.electrum/regtest/wallets/restored_wallet_encrypted"));

        try {
            sut.loadWallet(result.getPath(), "correcthorsebatterystaple");
        } finally {
            Boolean closed = sut.closeWallet(result.getPath());
            assertThat(closed, is(true));
        }
    }

    @Test
    void testUnlockWalletSuccess() {
        RestoreResponse result = sut.restoreWallet(RestoreParams.builder()
                .text(sut.createMnemonicSeed().getPhrase())
                .walletPath("unlock_wallet")
                .password("correcthorsebatterystaple")
                .build());

        assertThat(result.getPath(), is("/home/electrum/.electrum/regtest/wallets/unlock_wallet"));

        try {
            sut.loadWallet(result.getPath(), "correcthorsebatterystaple");

            ListWalletEntry listWalletEntry0 = sut.listOpenWallets().stream()
                    .filter(it -> result.getPath().equals(it.getPath()))
                    .findFirst()
                    .orElseThrow();
            assertThat(listWalletEntry0.getUnlocked(), is(false));

            sut.unlockWallet(result.getPath(), "correcthorsebatterystaple");

            ListWalletEntry listWalletEntry1 = sut.listOpenWallets().stream()
                    .filter(it -> result.getPath().equals(it.getPath()))
                    .findFirst()
                    .orElseThrow();
            assertThat(listWalletEntry1.getUnlocked(), is(true));
        } finally {
            Boolean closed = sut.closeWallet(result.getPath());
            assertThat(closed, is(true));
        }
    }

    @Test
    void testGetSeed() {
        Seed result = sut.getMnemonicSeed(null, null);

        assertThat(result.getPhrase(), is("truth fever mom transfer steak immense lake jacket glide bring fancy electric"));
    }

    @Test
    void testListWallets() {
        List<ListWalletEntry> wallets = sut.listOpenWallets();
        assertThat(wallets, hasSize(greaterThanOrEqualTo(1)));

        ListWalletEntry listWalletEntry = wallets.stream()
                .filter(it -> it.getPath().equals(defaultWalletParams.getWalletPath()))
                .findFirst()
                .orElseThrow();

        assertThat("wallet is synchronized", listWalletEntry.getSynced(), either(is(true)).or(is(false)));
        assertThat("wallet is locked", listWalletEntry.getUnlocked(), is(true));
    }

    @Test
    void testLoadWallet() {
        sut.loadWallet(defaultWalletParams.getWalletPath(), defaultWalletParams.getPassword().orElse(null));
    }

    @Test
    void testLoadWalletError() {
        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            sut.loadWallet("/non/existing/wallet", null);
        });

        ErrorMessage error = e.getErrorMessage();
        assertThat(error.getMessage(), is("internal error while executing RPC"));
        assertThat(error.getCode(), is(2));
    }

    @Test
    void testCloseWallet() {
        boolean result = sut.closeWallet(defaultWalletParams.getWalletPath());

        assertThat(result, is(true));
    }

    @Test
    void testCloseWalletError() {
        Boolean success = sut.closeWallet("/non/existing/wallet");

        assertThat(success, is(false));
    }

    @Test
    void testOnchainHistory() {
        OnchainHistory history = sut.getOnchainHistory(OnchainHistoryParams.builder()
                .walletPath(defaultWalletParams.getWalletPath())
                .build());

        assertThat(history.getTransactions(), is(hasSize(greaterThanOrEqualTo(0))));
    }

    @Test
    void testOnchainHistoryWithParamsHeight() {
        OnchainHistory history = sut.getOnchainHistory(OnchainHistoryParams.builder()
                .walletPath(defaultWalletParams.getWalletPath())
                .fromHeight(0)
                .toHeight(Integer.MAX_VALUE)
                .build());

        assertThat(history.getTransactions(), is(hasSize(greaterThanOrEqualTo(0))));
    }

    @Test
    void testOnchainHistoryWithParamsYear() {
        OnchainHistory history = sut.getOnchainHistory(OnchainHistoryParams.builder()
                .walletPath(defaultWalletParams.getWalletPath())
                .year(LocalDate.now().getYear())
                .build());

        assertThat(history.getTransactions(), is(hasSize(greaterThanOrEqualTo(0))));
    }

    @Test
    void testOnchainHistoryWithParamsError() {
        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            sut.getOnchainHistory(OnchainHistoryParams.builder()
                    .year(LocalDate.now().getYear())
                    .fromHeight(0)
                    .toHeight(Integer.MAX_VALUE)
                    .walletPath(defaultWalletParams.getWalletPath())
                    .build());
        });

        ErrorMessage error = e.getErrorMessage();
        assertThat(error.getMessage(), is("timestamp and block height based filtering cannot be used together"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testOnchainCapitalGains() {
        OnchainSummary summary = sut.getOnchainCapitalGains(OnchainCapitalGainsParams.builder()
                .walletPath(defaultWalletParams.getWalletPath())
                .build());

        assertThat(summary.getStartBalance().isZero(), is(true));
        assertThat(summary.getEndBalance().isZero(), is(true));
        assertThat(summary.getIncoming().isZero(), is(true));
        assertThat(summary.getOutgoing().isZero(), is(true));
    }

    @Test
    void testWalletSynchronized() throws ExecutionException, InterruptedException, TimeoutException {
        boolean walletSynchronized0 = sut.isWalletSynchronized(defaultWalletParams.getWalletPath());
        assertThat(walletSynchronized0, either(is(true)).or(is(false)));

        sut.waitForWalletSynchronization(defaultWalletParams.getWalletPath()).get(30, TimeUnit.SECONDS);

        boolean walletSynchronized1 = sut.isWalletSynchronized(defaultWalletParams.getWalletPath());
        assertThat("wallet is synchronized", walletSynchronized1, is(true));
    }

    @Test
    void testWalletSynchronizedError() {
        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            sut.isWalletSynchronized("/non/existing/wallet");
        });

        ErrorMessage error = e.getErrorMessage();
        assertThat(error.getMessage(), is("wallet not loaded"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testOwnerOfAddress() {
        Boolean ownerOfAddress = sut.isOwnerOfAddress(firstAddress, defaultWalletParams.getWalletPath());
        assertThat("address is controlled by wallet", ownerOfAddress, is(true));

        Boolean ownerOfAddress2 = sut.isOwnerOfAddress(addressNotControlledByWallet, defaultWalletParams.getWalletPath());
        assertThat("address is not controlled by wallet", ownerOfAddress2, is(false));
    }

    @Test
    void testGetUnusedAddress() {
        Optional<String> unusedAddressOrEmpty = this.sut.getUnusedAddress(defaultWalletParams.getWalletPath());
        String unusedAddress = unusedAddressOrEmpty.orElseThrow();

        assertThat(unusedAddress, startsWith("bcrt1"));
    }

    @Test
    void testGetPublicKeys() {
        List<String> publicKeys = this.sut.getPublicKeys(firstAddress, defaultWalletParams.getWalletPath());
        String firstPublicKey = publicKeys.stream().findFirst()
                .orElseThrow(IllegalStateException::new);

        assertThat(firstPublicKey, is("02595181ef386bf74a43efcb03b34b5843acdd1883c78393d933903e8d2e4baf1c"));
    }

    @Test
    void testListAddresses() {
        List<String> addresses = sut.listAddresses(ListAddressParams.all(null));

        assertThat(addresses, hasSize(greaterThan(0)));
        assertThat(addresses, hasItem(firstAddress));
    }

    @Test
    void testListAddressesWithBalance() {
        List<AddressWithBalance> addresses = sut.listAddressesWithBalance(ListAddressParams.all(null));

        assertThat(addresses, hasSize(greaterThan(0)));

        AddressWithBalance addressWithBalance = addresses.stream()
                .filter(it -> firstAddress.equals(it.getAddress()))
                .findFirst()
                .orElseThrow();
        assertThat(addressWithBalance.getBalance(), is(TxoValue.zero()));
    }

    @Test
    void testGetUtxos() {
        Utxos utxos = sut.getUtxos(null);
        assertThat(utxos.isEmpty(), is(true));
    }

    @Test
    void testSetLabel() {
        List<AddressWithBalance> addressesWithLabels0 = sut.listAddressesWithBalance(ListAddressParams.all(null)).stream()
                .filter(it -> it.getLabel().isPresent())
                .toList();
        assertThat(addressesWithLabels0, hasSize(0));

        String label = "label0";
        sut.setLabel(firstAddress, label, null);

        List<AddressWithBalance> addressesWithLabels1 = sut.listAddressesWithBalance(ListAddressParams.all(null)).stream()
                .filter(it -> it.getLabel().isPresent())
                .toList();
        assertThat(addressesWithLabels1, hasSize(1));

        AddressWithBalance first = addressesWithLabels1.getFirst();
        assertThat(first.getAddress(), is(firstAddress));
        assertThat(first.getLabel().orElseThrow(), is(label));
    }

    @Test
    void testGetBalance() {
        Balance balance = sut.getBalance(null);

        assertThat(balance, is(notNullValue()));
        assertThat(balance.getTotal(), is(notNullValue()));
        assertThat(balance.getTotalOnChain(), is(notNullValue()));
        assertThat(balance.getUnconfirmed(), is(notNullValue()));
        assertThat(balance.getConfirmed(), is(notNullValue()));
        assertThat(balance.getSpendable(), is(notNullValue()));
        assertThat(balance.getUnmatured(), is(notNullValue()));
    }

    @Test
    void testGetBalanceError() {
        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            sut.getBalance("/non/existing/wallet");
        });

        ErrorMessage error = e.getErrorMessage();
        assertThat(error.getMessage(), is("wallet not loaded"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testGetBalanceErrorWalletNotLoaded() {
        Boolean closed = sut.closeWallet(null);
        assertThat(closed, is(true));

        JsonRpcException e = Assertions.assertThrows(JsonRpcException.class, () -> {
            Balance ignoredOnPurpose = sut.getBalance(null);
        });

        ErrorMessage error = e.getErrorMessage();
        assertThat(error.getMessage(), is("wallet not loaded"));
        assertThat(error.getCode(), is(1));
    }

    @Test
    void testSignAndVerifyMessage() {
        String address = firstAddress;
        String randomMessage = RandomStringUtils.randomAlphanumeric(127);

        String signedMessage = sut.signMessage(address, randomMessage, defaultWalletParams.getWalletPath(), null);

        Boolean valid = sut.verifyMessage(address, signedMessage, randomMessage);
        assertThat(valid, is(true));

        Boolean valid2 = sut.verifyMessage(address, signedMessage, "21" + randomMessage);
        assertThat(valid2, is(false));

        String newAddress = sut.createNewAddress(defaultWalletParams.getWalletPath());
        Boolean valid3 = sut.verifyMessage(newAddress, signedMessage, randomMessage);
        assertThat(valid3, is(false));

        Boolean valid4 = sut.verifyMessage(addressNotControlledByWallet, signedMessage, randomMessage);
        assertThat(valid4, is(false));
    }

    @Test
    void testSignAndVerifyMessageWithWhitespaces() {
        String address = sut.createNewAddress(defaultWalletParams.getWalletPath());
        String message = "A message with whitespaces.";

        String signedMessage = sut.signMessage(address, message, defaultWalletParams.getWalletPath(), null);

        Boolean valid = sut.verifyMessage(address, signedMessage, message);
        assertThat(valid, is(true));
    }

    @Test
    void testSignMessageWithNonDefaultWallet() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("sign_message_" + RandomStringUtils.randomAlphanumeric(8))
                .build());

        try {
            sut.loadWallet(wallet.getPath(), null);
            String address = sut.createNewAddress(wallet.getPath());
            assertThat(sut.isOwnerOfAddress(address, defaultWalletParams.getWalletPath()), is(false));

            String signedMessage = sut.signMessage(address, "message", wallet.getPath(), null);

            assertThat(sut.verifyMessage(address, signedMessage, "message"), is(true));
        } finally {
            sut.closeWallet(wallet.getPath());
        }
    }

    @Test
    void testSetLabelWithQuotesAndUnicode() {
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("label_" + RandomStringUtils.randomAlphanumeric(8))
                .build());

        try {
            sut.loadWallet(wallet.getPath(), null);
            String address = sut.createNewAddress(wallet.getPath());
            // electrum replaces newlines with spaces
            String label = "it's \"quoted\" \\ ünïcödé ₿";

            sut.setLabel(address, label, wallet.getPath());

            AddressWithBalance result = sut.listAddressesWithBalance(ListAddressParams.all(wallet.getPath())).stream()
                    .filter(it -> address.equals(it.getAddress()))
                    .findFirst()
                    .orElseThrow();
            assertThat(result.getLabel().orElseThrow(), is(label));
        } finally {
            sut.closeWallet(wallet.getPath());
        }
    }

    @Test
    void testEncryptAndDecryptMessage() {
        List<String> publicKeys = this.sut.getPublicKeys(firstAddress, defaultWalletParams.getWalletPath());
        String firstPublicKey = publicKeys.stream()
                .findFirst().orElseThrow(IllegalStateException::new);

        String message = RandomStringUtils.randomAlphanumeric(255);
        String encryptedMessage = this.sut.encryptMessage(firstPublicKey, message);

        assertThat(encryptedMessage, is(not(emptyOrNullString())));

        String decryptedMessage = this.sut.decryptMessage(firstPublicKey, encryptedMessage, null, null);
        assertThat(decryptedMessage, is(message));
    }

    @Test
    void testDaemonVersion() {
        Version version = sut.daemonVersion();

        assertThat(version.getVersion(), is(not(emptyOrNullString())));
    }

    @Test
    void testDaemonVersionInfo() {
        Map<String, String> versionInfo = sut.daemonVersionInfo();

        assertThat(versionInfo, is(notNullValue()));
    }

    @Test
    void testValidateAddress() {
        assertThat(sut.isValidAddress(firstAddress), is(true));
        assertThat(sut.isValidAddress(addressNotControlledByWallet), is(true));
        assertThat(sut.isValidAddress("invalid_address"), is(false));
    }

    @Test
    void testAddRequest0() {
        AddRequestResponse result = sut.addRequest(AddRequestParams.builder()
                .amount(TxoValue.of(21_000))
                .build());
        assertThat(result, is(notNullValue()));
        assertThat(result.getAmount(), is(21_000L));
        assertThat(result.getMessage(), is(""));
        assertThat(result.isLightning(), is(false));
        assertThat(result.getRequestId(), is(not(emptyOrNullString())));
        assertThat(result.getExpiry(), is(greaterThanOrEqualTo(1L)));
        assertThat(result.getTimestamp(), is(greaterThanOrEqualTo(1L)));
        assertThat(result.getStatus(), is(0));
        assertThat(result.getStatusMessage(), is("Expires in about 1 hour"));
    }

    @Test
    void testAddRequest1ZeroAmount() {
        AddRequestResponse result = sut.addRequest(AddRequestParams.builder()
                .amount(TxoValue.of(0))
                .build());
        assertThat(result, is(notNullValue()));
        assertThat(result.getAmount(), is(nullValue()));
    }

    @Test
    void testAddRequest2Expired() {
        AddRequestResponse result = sut.addRequest(AddRequestParams.builder()
                .amount(TxoValue.of(21_000))
                .expiry(Duration.ofSeconds(1).negated())
                .build());
        assertThat(result, is(notNullValue()));
        assertThat(result.getExpiry(), is(-1L));
        assertThat(result.getStatus(), is(1));
        assertThat(result.getStatusMessage(), is("Expired"));
    }

    @Test
    void testAddRequest3NeverExpire() {
        AddRequestResponse result = sut.addRequest(AddRequestParams.builder()
                .amount(TxoValue.of(21_000))
                .expiry(Duration.ZERO)
                .build());
        assertThat(result, is(notNullValue()));
        assertThat(result.getAmount(), is(21_000L));
        assertThat(result.getStatusMessage(), is("Unpaid"));
    }

    @Test
    void testPaytoErrorNotEnoughFunds() {
        String address = sut.createNewAddress(defaultWalletParams.getWalletPath());

        JsonRpcException exception = Assertions.assertThrows(JsonRpcException.class, () -> {
            RawTx ignoredOnPurpose = sut.createTransaction(PaytoParams.builder()
                    .destination(address)
                    .changeAddress(address)
                    .amount(Coin.valueOf(2_100).toBtc().toPlainString())
                    .fee(Coin.valueOf(2_100).toBtc().toPlainString())
                    .walletPath(defaultWalletParams.getWalletPath())
                    .password(defaultWalletParams.getPassword().orElse(null))
                    .unsigned(false)
                    .addTransaction(true)
                    .build());
        });
        ErrorMessage error = exception.getErrorMessage();
        assertThat(error.getCode(), is(2));
        assertThat(error.getMessage(), is(equalToIgnoringCase("internal error while executing RPC")));
        assertThat(error.getData(), is(notNullValue()));

        JsonNode errorData = error.getData();
        assertThat(errorData.get("exception"), is(notNullValue()));
        assertThat(errorData.get("exception").asText(""), startsWith("NotEnoughFunds"));
    }
}
