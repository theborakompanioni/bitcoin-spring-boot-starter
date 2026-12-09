package org.tbk.bitcoin.zeromq.client;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.tbk.bitcoin.common.genesis.GenesisBlock;
import org.tbk.bitcoin.zeromq.test.GenesisBlockPublisher;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@Slf4j
public class MessagePublishServiceTest {

    @Test
    void itShouldPublishGenesisBlock() throws TimeoutException, ExecutionException, InterruptedException {
        MessagePublishService<byte[]> genesisBlockPublishService = new MessagePublishService<>(new GenesisBlockPublisher());

        CompletableFuture<List<byte[]>> blocksRef = new CompletableFuture<>();

        // subscribe synchronously before starting - messages submitted before subscription are dropped
        Flux.from(genesisBlockPublishService)
                .subscribe(it -> blocksRef.complete(Collections.singletonList(it)));

        genesisBlockPublishService.startAsync();
        try {
            genesisBlockPublishService.awaitRunning(Duration.ofSeconds(10));

            List<byte[]> blocks = blocksRef.get(10, TimeUnit.SECONDS);

            assertThat(blocks, hasSize(1));
            assertThat(blocks.get(0), is(GenesisBlock.get().toByteArray()));
        } finally {
            genesisBlockPublishService.stopAsync().awaitTerminated(Duration.ofSeconds(10L));
        }
    }

    @Test
    void itShouldPropagateErrorsToSubscribers() throws TimeoutException {
        IllegalStateException error = new IllegalStateException("test");
        MessagePublishService<byte[]> sut = new MessagePublishService<>(new MessagePublisherFactory<>() {
            @Override
            public String getTopicName() {
                return "test";
            }

            @Override
            public Flux<byte[]> create() {
                // delay the error so that the subscriber below is registered beforehand
                return Flux.<byte[]>error(error).delaySubscription(Duration.ofMillis(100));
            }
        });

        CompletableFuture<Throwable> errorRef = new CompletableFuture<>();
        Flux.from(sut).subscribe(it -> {
        }, errorRef::complete);

        sut.startAsync();
        try {
            sut.awaitRunning(Duration.ofSeconds(10));

            Throwable received = assertDoesNotThrow(() -> errorRef.get(10, TimeUnit.SECONDS));
            assertThat(received, is(error));
        } finally {
            sut.stopAsync().awaitTerminated(Duration.ofSeconds(10L));
        }
    }
}
