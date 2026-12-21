package org.tbk.electrum;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import static java.util.Objects.requireNonNull;

/**
 * A minimal JSON-RPC 2.0 client for the electrum daemon (http, basic auth, named params).
 *
 * <p>Thread-safe. Never logs params or bodies, as they can contain secrets.
 */
@Slf4j
final class JsonRpcClient implements AutoCloseable {
    private static final Duration POLL_INTERVAL = Duration.ofMillis(100);

    private final JsonMapper jsonMapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    private final AtomicLong idGenerator = new AtomicLong();

    private final URI uri;
    private final String authorization;
    private final Duration requestTimeout;
    private final HttpClient httpClient;

    JsonRpcClient(URI uri, String username, String password, Duration connectTimeout, Duration requestTimeout) {
        this.uri = requireNonNull(uri);
        this.authorization = "Basic " + Base64.getEncoder()
                .encodeToString("%s:%s".formatted(username, password).getBytes(StandardCharsets.UTF_8));
        this.requestTimeout = requireNonNull(requestTimeout);
        this.httpClient = HttpClient.newBuilder()
                // the daemon does not support HTTP/2, avoid sending an upgrade request
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    void call(String method, Map<String, ?> params) {
        call(method, params, JsonNode.class);
    }

    @Nullable
    <T> T call(String method, Map<String, ?> params, Class<T> resultType) {
        return call(method, params, jsonMapper.constructType(resultType));
    }

    @Nullable
    <T> T call(String method, Map<String, ?> params, TypeReference<T> resultType) {
        return call(method, params, jsonMapper.constructType(resultType));
    }

    <T> T callNonNull(String method, Map<String, ?> params, Class<T> resultType) {
        return requireResult(method, call(method, params, resultType));
    }

    <T> T callNonNull(String method, Map<String, ?> params, TypeReference<T> resultType) {
        return requireResult(method, call(method, params, resultType));
    }

    private static <T> T requireResult(String method, @Nullable T result) {
        if (result == null) {
            throw new ElectrumException("Missing result for '%s'".formatted(method));
        }
        return result;
    }

    /**
     * Named params without {@code null} values, so that the daemon applies its defaults.
     */
    static Map<String, Object> params(Object... keyValues) {
        Map<String, Object> params = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            if (keyValues[i + 1] != null) {
                params.put((String) keyValues[i], keyValues[i + 1]);
            }
        }
        return params;
    }

    /**
     * Poll until the condition holds.
     *
     * @return {@code false} if the timeout elapsed before
     */
    static boolean poll(BooleanSupplier condition, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() - deadline >= 0) {
                return false;
            }
            try {
                Thread.sleep(POLL_INTERVAL);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ElectrumException("Interrupted while waiting", e);
            }
        }
        return true;
    }

    @Nullable
    private <T> T call(String method, Map<String, ?> params, JavaType resultType) {
        long start = System.nanoTime();
        try {
            JsonNode result = send(method, params);
            return result == null || result.isNull() ? null : jsonMapper.treeToValue(result, resultType);
        } catch (JacksonException e) {
            throw new ElectrumException("Invalid response for '%s'".formatted(method), e);
        } finally {
            log.debug("electrum rpc '{}' took {}ms", method, Duration.ofNanos(System.nanoTime() - start).toMillis());
        }
    }

    @Nullable
    private JsonNode send(String method, Map<String, ?> params) {
        ObjectNode request = jsonMapper.createObjectNode()
                .put("jsonrpc", "2.0")
                .put("id", idGenerator.incrementAndGet())
                .put("method", method);
        request.set("params", jsonMapper.valueToTree(params));

        HttpRequest httpRequest = HttpRequest.newBuilder(uri)
                .timeout(requestTimeout)
                .header("Authorization", authorization)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonMapper.writeValueAsString(request), StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = execute(method, httpRequest);

        int status = response.statusCode();
        if (status == 401 || status == 403) {
            throw new ElectrumAuthenticationException(status);
        }

        JsonNode body = parseOrNull(response.body());
        JsonNode error = body == null ? null : body.get("error");
        if (error != null && !error.isNull()) {
            throw toRpcException(error);
        }
        if (status < 200 || status >= 300) {
            throw new ElectrumException("Unexpected http status %d for '%s'".formatted(status, method));
        }
        if (body == null || !body.has("result")) {
            throw new ElectrumException("Invalid response for '%s'".formatted(method));
        }
        return body.get("result");
    }

    private HttpResponse<String> execute(String method, HttpRequest httpRequest) {
        try {
            return httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new ElectrumTransportException("Timeout while calling '%s'".formatted(method), e);
        } catch (IOException e) {
            throw new ElectrumTransportException("Error while calling '%s'".formatted(method), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ElectrumException("Interrupted while calling '%s'".formatted(method), e);
        }
    }

    @Nullable
    private JsonNode parseOrNull(String body) {
        try {
            JsonNode node = jsonMapper.readTree(body);
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException e) {
            return null;
        }
    }

    private static ElectrumRpcException toRpcException(JsonNode error) {
        JsonNode exception = error.path("data").path("exception");
        return new ElectrumRpcException(
                error.path("code").asInt(),
                error.path("message").asString(""),
                exception.isString() ? exception.asString() : null
        );
    }

    @Override
    public void close() {
        // do not wait for in-flight requests
        httpClient.shutdownNow();
    }
}
