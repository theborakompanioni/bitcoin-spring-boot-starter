package org.tbk.electrum;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * A local http server answering json rpc requests with canned responses.
 */
final class StubDaemon implements AutoCloseable {
    private static final JsonMapper jsonMapper = JsonMapper.builder().build();

    record Request(Headers headers, JsonNode body) {
        String method() {
            return body.get("method").asString();
        }

        JsonNode params() {
            return body.get("params");
        }
    }

    record Response(int status, String body, Duration delay) {
    }

    private final HttpServer server;
    private final Queue<Response> responses = new ConcurrentLinkedQueue<>();
    private final List<Request> requests = new CopyOnWriteArrayList<>();

    StubDaemon() {
        try {
            this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        this.server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        this.server.createContext("/", this::handle);
        this.server.start();
    }

    URI uri() {
        return URI.create("http://localhost:%d".formatted(server.getAddress().getPort()));
    }

    ElectrumDaemon client() {
        return client(Duration.ofSeconds(10));
    }

    ElectrumDaemon client(Duration requestTimeout) {
        return new ElectrumClientFactory(Duration.ofSeconds(1), requestTimeout).create(uri(), "user", "password");
    }

    StubDaemon result(String resultJson) {
        return respond(200, "{\"jsonrpc\": \"2.0\", \"id\": 1, \"result\": %s}".formatted(resultJson));
    }

    StubDaemon error(int code, String message, String exception) {
        return respond(200, """
                {"jsonrpc": "2.0", "id": 1, "error": {"code": %d, "message": "%s", "data": {"exception": "%s", "traceback": "..."}}}
                """.formatted(code, message, exception));
    }

    StubDaemon respond(int status, String body) {
        return respond(status, body, Duration.ZERO);
    }

    StubDaemon respond(int status, String body, Duration delay) {
        responses.add(new Response(status, body, delay));
        return this;
    }

    List<Request> requests() {
        return requests;
    }

    Request lastRequest() {
        return requests.getLast();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            byte[] requestBody = exchange.getRequestBody().readAllBytes();
            requests.add(new Request(exchange.getRequestHeaders(), jsonMapper.readTree(requestBody)));

            Response response = responses.poll();
            if (response == null) {
                response = new Response(500, "no response configured", Duration.ZERO);
            }
            if (response.delay().isPositive()) {
                Thread.sleep(response.delay());
            }

            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(response.status(), body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
