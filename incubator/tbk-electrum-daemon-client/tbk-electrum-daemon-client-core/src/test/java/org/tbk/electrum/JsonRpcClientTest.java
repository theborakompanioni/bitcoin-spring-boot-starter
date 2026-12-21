package org.tbk.electrum;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class JsonRpcClientTest {

    private StubDaemon daemon;

    @BeforeEach
    void setUp() {
        daemon = new StubDaemon();
    }

    @AfterEach
    void tearDown() {
        daemon.close();
    }

    @Test
    void itShouldSendJsonRpcRequest() {
        daemon.result("\"4.8.4\"");

        try (ElectrumDaemon client = daemon.client()) {
            client.daemonVersion();
        }

        StubDaemon.Request request = daemon.lastRequest();
        assertThat(request.body().get("jsonrpc").asString(), is("2.0"));
        assertThat(request.body().get("id").isIntegralNumber(), is(true));
        assertThat(request.method(), is("version"));
        assertThat(request.params().isObject(), is(true));
        assertThat(request.params().isEmpty(), is(true));
        assertThat(request.headers().getFirst("Content-Type"), is("application/json"));
    }

    @Test
    void itShouldUseNewIdForEveryRequest() {
        daemon.result("\"4.8.4\"").result("\"4.8.4\"");

        try (ElectrumDaemon client = daemon.client()) {
            client.daemonVersion();
            client.daemonVersion();
        }

        long id0 = daemon.requests().get(0).body().get("id").asLong();
        long id1 = daemon.requests().get(1).body().get("id").asLong();
        assertThat(id0, is(not(id1)));
    }

    @Test
    void itShouldSendBasicAuthOnEveryRequest() {
        daemon.result("\"4.8.4\"").result("\"4.8.4\"");

        try (ElectrumDaemon client = daemon.client()) {
            client.daemonVersion();
            client.daemonVersion();
        }

        String expected = "Basic " + Base64.getEncoder().encodeToString("user:password".getBytes(StandardCharsets.UTF_8));
        assertThat(daemon.requests(), hasSize(2));
        daemon.requests().forEach(it -> assertThat(it.headers().getFirst("Authorization"), is(expected)));
    }

    @Test
    void itShouldNotRequestHttp2Upgrade() {
        daemon.result("\"4.8.4\"");

        try (ElectrumDaemon client = daemon.client()) {
            client.daemonVersion();
        }

        assertThat(daemon.lastRequest().headers().containsKey("Upgrade"), is(false));
        assertThat(daemon.lastRequest().headers().containsKey("Http2-settings"), is(false));
    }

    @Test
    void itShouldOmitNullParams() {
        daemon.result("true");

        try (ElectrumDaemon client = daemon.client()) {
            client.wallet("/wallet").load();
        }

        assertThat(daemon.lastRequest().params().has("password"), is(false));
        assertThat(daemon.lastRequest().params().size(), is(1));
    }

    @Test
    void itShouldAcceptNullResult() {
        daemon.result("null");

        try (ElectrumDaemon client = daemon.client()) {
            assertThat(client.wallet("/wallet").getUnusedAddress(), is(Optional.empty()));
        }
    }

    @Test
    void itShouldFailOnMissingRequiredResult() {
        daemon.result("null");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumException e = assertThrows(ElectrumException.class, () -> client.wallet("/wallet").createNewAddress());
            assertThat(e.getMessage(), containsString("createnewaddress"));
        }
    }

    @Test
    void itShouldExposeRpcError() {
        daemon.error(2, "internal error while executing RPC", "NotEnoughFunds()");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumRpcException e = assertThrows(ElectrumRpcException.class, () -> client.wallet("/wallet").getBalance());

            assertThat(e.getCode(), is(2));
            assertThat(e.getMessage(), is("internal error while executing RPC"));
            assertThat(e.getDaemonException(), is(Optional.of("NotEnoughFunds()")));
            assertThat(e.toString(), containsString("NotEnoughFunds()"));
        }
    }

    @Test
    void itShouldExposeRpcErrorWithoutData() {
        daemon.respond(200, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"error\": {\"code\": 1, \"message\": \"wallet not loaded\"}}");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumRpcException e = assertThrows(ElectrumRpcException.class, () -> client.wallet("/wallet").getBalance());

            assertThat(e.getCode(), is(1));
            assertThat(e.getMessage(), is("wallet not loaded"));
            assertThat(e.getDaemonException(), is(Optional.empty()));
        }
    }

    @Test
    void itShouldExposeRpcErrorOnNonSuccessStatus() {
        daemon.respond(500, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"error\": {\"code\": -32601, \"message\": \"Method not found\"}}");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumRpcException e = assertThrows(ElectrumRpcException.class, () -> client.wallet("/wallet").getBalance());
            assertThat(e.getCode(), is(-32601));
        }
    }

    @Test
    void itShouldThrowAuthenticationExceptionOn401And403() {
        daemon.respond(401, "Unauthorized").respond(403, "Forbidden");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumAuthenticationException e401 = assertThrows(ElectrumAuthenticationException.class, client::getInfo);
            ElectrumAuthenticationException e403 = assertThrows(ElectrumAuthenticationException.class, client::getInfo);

            assertThat(e401.getStatusCode(), is(401));
            assertThat(e403.getStatusCode(), is(403));
        }
    }

    @Test
    void itShouldThrowOnUnexpectedStatus() {
        daemon.respond(500, "Internal Server Error");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumException e = assertThrows(ElectrumException.class, client::getInfo);

            assertThat(e.getClass(), is(ElectrumException.class));
            assertThat(e.getMessage(), containsString("500"));
        }
    }

    @Test
    void itShouldThrowOnMalformedJson() {
        daemon.respond(200, "{not json");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumException e = assertThrows(ElectrumException.class, client::getInfo);
            assertThat(e.getClass(), is(ElectrumException.class));
        }
    }

    @Test
    void itShouldThrowOnUnexpectedResultType() {
        daemon.result("{\"unexpected\": \"object\"}");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumException e = assertThrows(ElectrumException.class, () -> client.isValidAddress("address"));
            assertThat(e.getClass(), is(ElectrumException.class));
        }
    }

    @Test
    void itShouldTimeOutSlowResponses() {
        daemon.respond(200, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": true}", Duration.ofSeconds(5));

        try (ElectrumDaemon client = daemon.client(Duration.ofMillis(200))) {
            assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
                assertThrows(ElectrumTransportException.class, () -> client.isValidAddress("address"));
            });
        }
    }

    @Test
    void itShouldFailFastIfConnectionIsRefused() {
        URI uri;
        try (StubDaemon stoppedDaemon = new StubDaemon()) {
            uri = stoppedDaemon.uri();
        }

        try (ElectrumDaemon client = new ElectrumClientFactory().create(uri, "user", "password")) {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
                assertThrows(ElectrumTransportException.class, client::getInfo);
            });
        }
    }

    @Test
    void itShouldRestoreInterruptFlag() throws Exception {
        daemon.respond(200, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": true}", Duration.ofSeconds(5));

        AtomicReference<Throwable> error = new AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();
        try (ElectrumDaemon client = daemon.client()) {
            Thread thread = Thread.ofVirtual().start(() -> {
                try {
                    client.isValidAddress("address");
                } catch (Throwable e) {
                    error.set(e);
                }
                interrupted.set(Thread.currentThread().isInterrupted());
            });
            awaitRequests(1);
            thread.interrupt();
            thread.join(Duration.ofSeconds(3));
        }

        assertThat(error.get(), is(instanceOf(ElectrumException.class)));
        assertThat(interrupted.get(), is(true));
    }

    @Test
    void itShouldAbortInFlightRequestsOnClose() throws Exception {
        daemon.respond(200, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": true}", Duration.ofSeconds(10));

        ElectrumDaemon client = daemon.client();
        CompletableFuture<Boolean> call = CompletableFuture.supplyAsync(() -> client.isValidAddress("address"));
        awaitRequests(1);

        assertTimeoutPreemptively(Duration.ofSeconds(3), client::close);

        Exception e = assertThrows(Exception.class, () -> call.get(3, TimeUnit.SECONDS));
        assertThat(e.getCause(), is(instanceOf(ElectrumException.class)));
    }

    @Test
    void itShouldNotExposePasswordInExceptions() {
        daemon.error(2, "internal error while executing RPC", "InvalidPassword()");

        try (ElectrumDaemon client = daemon.client()) {
            ElectrumException e = assertThrows(ElectrumException.class, () -> client.wallet("/wallet", "s3cr3t").getMnemonicSeed());

            assertThat(e.toString(), not(containsString("s3cr3t")));
            assertThat(e.getMessage(), not(containsString("s3cr3t")));
        }
    }

    private void awaitRequests(int count) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (daemon.requests().size() < count) {
            if (System.nanoTime() > deadline) {
                throw new IllegalStateException("request has not been received");
            }
            Thread.sleep(10);
        }
    }
}
