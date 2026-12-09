package org.tbk.bitcoin.regtest.electrum.faucet;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.arteam.simplejsonrpc.client.exception.JsonRpcException;
import com.github.arteam.simplejsonrpc.core.domain.ErrorMessage;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SimpleElectrumRegtestFaucetRetryTest {

    private static JsonRpcException electrumError(int code, String message, String exception) {
        ObjectNode data = JsonNodeFactory.instance.objectNode().put("exception", exception);
        return new JsonRpcException(new ErrorMessage(code, message, data));
    }

    private static JsonRpcException retryableError() {
        return electrumError(2, "internal error while executing RPC", "NotEnoughFunds()");
    }

    @Test
    void itShouldDetectRetryableErrors() {
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(retryableError()), is(true));
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(new RuntimeException(retryableError())), is(true));
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(electrumError(2, "internal error while executing RPC",
                "TxBroadcastServerReturnedError('bad-txns-inputs-missingorspent')")), is(true));

        assertThat(SimpleElectrumRegtestFaucet.isRetryable(new IllegalStateException()), is(false));
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(electrumError(1, "internal error while executing RPC", "NotEnoughFunds()")), is(false));
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(electrumError(2, "other", "NotEnoughFunds()")), is(false));
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(electrumError(2, "internal error while executing RPC", "Other()")), is(false));
        assertThat(SimpleElectrumRegtestFaucet.isRetryable(new JsonRpcException(new ErrorMessage(2, "internal error while executing RPC", null))), is(false));
    }

    @Test
    void itShouldPropagateNonRetryableErrorsImmediately() {
        IllegalStateException error = new IllegalStateException("not retryable");
        AtomicInteger subscriptions = new AtomicInteger();

        Mono<Object> mono = Mono.defer(() -> {
                    subscriptions.incrementAndGet();
                    return Mono.error(error);
                })
                .retryWhen(SimpleElectrumRegtestFaucet.requestBitcoinRetryHandler(Duration.ofMillis(1)));

        // previously, non-retryable errors were swallowed and the flow hung until the overall timeout
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> mono.block(Duration.ofSeconds(5)));
        assertThat(e, is(sameInstance(error)));
        assertThat(subscriptions.get(), is(1));
    }

    @Test
    void itShouldRetryRetryableErrorsAndPropagateOriginalErrorWhenExhausted() {
        JsonRpcException error = retryableError();
        AtomicInteger subscriptions = new AtomicInteger();

        Mono<Object> mono = Mono.defer(() -> {
                    subscriptions.incrementAndGet();
                    return Mono.error(error);
                })
                .retryWhen(SimpleElectrumRegtestFaucet.requestBitcoinRetryHandler(Duration.ofMillis(1)));

        JsonRpcException e = assertThrows(JsonRpcException.class, () -> mono.block(Duration.ofSeconds(5)));
        assertThat(e, is(sameInstance(error)));
        assertThat(subscriptions.get(), is(4));
    }
}
