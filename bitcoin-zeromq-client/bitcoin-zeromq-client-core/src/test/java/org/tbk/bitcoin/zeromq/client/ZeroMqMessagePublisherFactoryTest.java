package org.tbk.bitcoin.zeromq.client;

import org.junit.jupiter.api.Test;
import org.zeromq.SocketType;
import org.zeromq.ZContext;
import org.zeromq.ZMQ;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

class ZeroMqMessagePublisherFactoryTest {

    private static final byte[] RAWTX_BODY = "rawtx-body".getBytes(StandardCharsets.UTF_8);
    private static final byte[] RAWBLOCK_BODY = "rawblock-body".getBytes(StandardCharsets.UTF_8);

    /**
     * Sends a message like bitcoind does: topic, body and a 4-byte sequence number.
     */
    private static void sendBitcoindMessage(ZMQ.Socket socket, String topic, byte[] body, int sequence) {
        socket.sendMore(topic);
        socket.sendMore(body);
        socket.send(new byte[]{(byte) sequence, 0, 0, 0});
    }

    @Test
    void itShouldEmitOnlyBodiesOfSubscribedTopicAndTerminateOnShutdown() throws Exception {
        try (ZContext context = new ZContext();
             ZMQ.Socket pub = context.createSocket(SocketType.PUB)) {
            pub.bind("tcp://127.0.0.1:*");
            String address = pub.getLastEndpoint();

            ZeroMqMessagePublisherFactory factory = ZeroMqMessagePublisherFactory.builder()
                    .topic(BitcoinZeroMqTopics.rawtx())
                    .address(address)
                    .build();

            MessagePublishService<byte[]> sut = new MessagePublishService<>(factory);

            List<byte[]> received = new CopyOnWriteArrayList<>();
            Flux.from(sut).subscribe(received::add);

            sut.startAsync().awaitRunning(Duration.ofSeconds(10));
            try {
                // the subscription is propagated asynchronously ("slow joiner") - publish until messages arrive
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                int sequence = 0;
                while (received.size() < 3 && System.nanoTime() < deadline) {
                    sendBitcoindMessage(pub, "rawblock", RAWBLOCK_BODY, sequence);
                    sendBitcoindMessage(pub, "rawtx", RAWTX_BODY, sequence);
                    sequence++;
                    Thread.sleep(50);
                }

                assertThat(received, hasSize(greaterThanOrEqualTo(3)));
                // neither other topics nor the sequence frame must be emitted
                assertThat(received, everyItem(is(RAWTX_BODY)));
            } finally {
                // shutdown interrupts the blocking receive - it must not hang
                sut.stopAsync().awaitTerminated(Duration.ofSeconds(10));
            }
        }
    }
}
