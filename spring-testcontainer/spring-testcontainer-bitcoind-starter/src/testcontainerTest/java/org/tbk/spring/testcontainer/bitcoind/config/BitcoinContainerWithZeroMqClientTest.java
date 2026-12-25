package org.tbk.spring.testcontainer.bitcoind.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomUtils;
import org.bitcoinj.base.Address;
import org.bitcoinj.core.Block;
import org.bitcoinj.base.Sha256Hash;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.bitcoin.regtest.BitcoindRegtestTestHelper;
import org.tbk.bitcoin.zeromq.client.MessagePublishService;
import reactor.core.Disposable;
import reactor.core.publisher.ConnectableFlux;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@Slf4j
@SpringBootTest
@ActiveProfiles("test")
class BitcoinContainerWithZeroMqClientTest {

    @SpringBootApplication(proxyBeanMethods = false)
    public static class BitcoinContainerClientTestApplication {

        public static void main(String[] args) {
            new SpringApplicationBuilder()
                    .sources(BitcoinContainerClientTestApplication.class)
                    .bannerMode(Banner.Mode.OFF)
                    .web(WebApplicationType.NONE)
                    .run(args);
        }
    }

    @Autowired
    private BitcoinClient bitcoinClient;

    @Autowired
    private MessagePublishService<Block> bitcoinBlockPublishService;

    @BeforeEach
    void setUp() throws IOException {
        BitcoindRegtestTestHelper.createDescriptorWallet(bitcoinClient, "");
    }

    @Test
    void testPubzmqrawblock() throws IOException, InterruptedException, ExecutionException {
        awaitBlockSubscriptionEstablished(Duration.ofSeconds(30));

        int amountOfBlocksToGenerate = RandomUtils.secure().randomInt(1, 10);

        // subscribe before generating blocks: the publish service only delivers messages to current subscribers.
        // blocks mined while awaiting the subscription might still arrive, hence received blocks are filtered.
        ConnectableFlux<Sha256Hash> receivedBlockHashesFlux = Flux.from(bitcoinBlockPublishService)
                .map(Block::getHash)
                .replay();
        Disposable connection = receivedBlockHashesFlux.connect();

        try {
            List<Sha256Hash> generatedBlockHashes = bitcoinClient.generateToAddress(amountOfBlocksToGenerate, bitcoinClient.getNewAddress());
            log.info("mined blocks {}", generatedBlockHashes);
            assertThat(generatedBlockHashes, hasSize(amountOfBlocksToGenerate));

            List<Sha256Hash> receivedBlockHashes = receivedBlockHashesFlux
                    .filter(generatedBlockHashes::contains)
                    .take(generatedBlockHashes.size())
                    .collectList()
                    .block(Duration.ofSeconds(10));

            // check that all blocks are received - block might not be received in order
            assertThat("all generated blocks are received via zeromq", receivedBlockHashes, containsInAnyOrder(generatedBlockHashes.toArray()));
        } finally {
            connection.dispose();
        }
    }

    /**
     * Messages published via zeromq before the subscription is established are dropped ("slow joiner").
     * The application context might be ready before the subscription is established, hence
     * blocks are mined until any block is received. Delivery might be delayed, so the received
     * block is not necessarily the one mined last.
     */
    private void awaitBlockSubscriptionEstablished(Duration timeout) throws IOException, InterruptedException, ExecutionException {
        Address address = bitcoinClient.getNewAddress();
        CompletableFuture<Block> anyBlockFuture = Flux.from(bitcoinBlockPublishService).next().toFuture();

        try {
            long deadline = System.nanoTime() + timeout.toNanos();
            while (System.nanoTime() < deadline) {
                Sha256Hash minedBlockHash = bitcoinClient.generateToAddress(1, address).getFirst();
                try {
                    anyBlockFuture.get(1, TimeUnit.SECONDS);
                    return;
                } catch (TimeoutException e) {
                    log.debug("no block received yet after mining {} - zeromq subscription is not established", minedBlockHash);
                }
            }
        } finally {
            anyBlockFuture.cancel(true);
        }
        throw new IllegalStateException("zeromq block subscription not established within " + timeout);
    }
}
