package org.tbk.electrum;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.Coin;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.params.RegTestParams;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.bitcoin.regtest.electrum.faucet.ElectrumRegtestFaucet;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.config.ElectrumDaemonJsonrpcConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

/**
 * Records responses of the electrum daemon as fixtures for unit tests.
 *
 * <p>Run after updating the electrum image: {@code ELECTRUM_RECORD_FIXTURES=true ./gradlew integTest --tests '*ElectrumResponseRecorderTest'}
 */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "ELECTRUM_RECORD_FIXTURES", matches = "true")
class ElectrumResponseRecorderTest {
    static final Path FIXTURE_DIR = Path.of("src/test/resources/fixtures/electrum");

    static final Coin FUNDING_AMOUNT = Coin.valueOf(21_000);
    static final String LABEL = "it's \"quoted\" ünïcödé ₿";

    private static final String WALLET_PATH = "/home/electrum/.electrum/regtest/wallets/default_wallet";

    private static final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    @SpringBootApplication(proxyBeanMethods = false)
    public static class ElectrumResponseRecorderTestApplication {
        @Bean
        @Primary
        WalletParams defaultWalletParams() {
            return WalletParams.builder().walletPath(WALLET_PATH).build();
        }
    }

    @Autowired
    private ElectrumDaemonJsonrpcConfig config;

    @Autowired
    private ElectrumRegtestFaucet electrumRegtestFaucet;

    @Autowired
    private ElectrumDaemon client;

    @Test
    void recordFixtures() throws Exception {
        client.wallet(WALLET_PATH).load();
        assertThat(client.awaitServerConnection(Duration.ofSeconds(30)), is(true));

        try (HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            Recorder recorder = new Recorder(httpClient);

            recorder.record("version", "version", Map.of());
            recorder.record("version_info", "version_info", Map.of());
            recorder.record("getinfo", "getinfo", Map.of());
            recorder.record("getfeerate", "getfeerate", Map.of());
            recorder.record("getconfig-error", "getconfig", Map.of("key", "non_existing_config_key"));
            recorder.record("getbalance-error", "getbalance", Map.of("wallet_path", "/non/existing/wallet"));

            String address = client.wallet(WALLET_PATH).createNewAddress();
            Sha256Hash txid = electrumRegtestFaucet.requestBitcoin(() -> Address.fromString(RegTestParams.get(), address), FUNDING_AMOUNT)
                    .block(Duration.ofSeconds(90));
            assertThat(txid, is(notNullValue()));
            client.wallet(WALLET_PATH).setLabel(address, LABEL);
            awaitAddressHistory(address);
            assertThat(client.wallet(WALLET_PATH).awaitSynchronization(Duration.ofSeconds(30)), is(true));

            recorder.record("getbalance", "getbalance", Map.of("wallet_path", WALLET_PATH));
            recorder.record("listaddresses-balance-labels", "listaddresses", Map.of("balance", true, "labels", true, "wallet_path", WALLET_PATH));
            recorder.record("listunspent", "listunspent", Map.of("wallet_path", WALLET_PATH));
            recorder.record("getaddressbalance", "getaddressbalance", Map.of("address", address));
            recorder.record("getaddressunspent", "getaddressunspent", Map.of("address", address));
            recorder.record("getaddresshistory", "getaddresshistory", Map.of("address", address));
            recorder.record("onchain_history", "onchain_history", Map.of("show_addresses", true, "show_fiat", false, "wallet_path", WALLET_PATH));
            recorder.record("onchain_capital_gains", "onchain_capital_gains", Map.of("wallet_path", WALLET_PATH));
            recorder.record("list_wallets", "list_wallets", Map.of());
            recorder.record("add_request", "add_request", Map.of("amount", "0.00021", "memo", "memo", "expiry", 3600, "force", true, "wallet_path", WALLET_PATH));

            JsonNode tx = recorder.record("gettransaction", "gettransaction", Map.of("txid", txid.toString(), "wallet_path", WALLET_PATH));
            recorder.record("deserialize", "deserialize", Map.of("tx", tx.get("result").asString()));

            Map<String, Object> payto = new LinkedHashMap<>();
            payto.put("destination", client.wallet(WALLET_PATH).createNewAddress());
            payto.put("amount", "0.000021");
            payto.put("fee", "0.000021");
            payto.put("locktime", 1);
            payto.put("unsigned", true);
            payto.put("wallet_path", WALLET_PATH);
            JsonNode psbt = recorder.record("payto-unsigned", "payto", payto);
            String psbtHex = HexFormat.of().formatHex(Base64.getDecoder().decode(psbt.get("result").asString()));
            recorder.record("deserialize-psbt", "deserialize", Map.of("tx", psbtHex));
        }
    }

    private void awaitAddressHistory(String address) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (client.getAddressHistory(address).isEmpty() || !client.wallet(WALLET_PATH).getUtxos().getUtxos().stream()
                .anyMatch(it -> it.getHeight() > 0 && address.equals(it.getAddress().orElse(null)))) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("funding transaction has not been confirmed");
            }
            Thread.sleep(500);
        }
    }

    private final class Recorder {
        private final HttpClient httpClient;
        private final String authorization;

        Recorder(HttpClient httpClient) {
            this.httpClient = httpClient;
            this.authorization = "Basic " + Base64.getEncoder()
                    .encodeToString("%s:%s".formatted(config.getUsername(), config.getPassword()).getBytes(StandardCharsets.UTF_8));
        }

        JsonNode record(String name, String method, Map<String, ?> params) throws Exception {
            String request = jsonMapper.writeValueAsString(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params));
            HttpResponse<String> response = httpClient.send(HttpRequest.newBuilder(config.getUri())
                    .header("Authorization", authorization)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(request))
                    .build(), HttpResponse.BodyHandlers.ofString());

            JsonNode body = jsonMapper.readTree(response.body());
            Files.createDirectories(FIXTURE_DIR);
            Files.writeString(FIXTURE_DIR.resolve(name + ".json"), jsonMapper.writeValueAsString(body) + "\n");
            return body;
        }
    }
}
