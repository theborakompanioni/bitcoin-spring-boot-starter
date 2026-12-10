package org.tbk.spring.lnurl.security.test.shared;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Reads the lines of a streamed response in the background, so tests can wait for them with a timeout.
 */
public final class ServerSentEventStream implements AutoCloseable {
    public static final String END_OF_STREAM = "<end of stream>";

    private final HttpResponse<InputStream> response;
    private final Duration readTimeout;
    private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
    private final Thread reader;

    ServerSentEventStream(HttpResponse<InputStream> response, Duration readTimeout) {
        this.response = response;
        this.readTimeout = readTimeout;
        this.reader = Thread.ofVirtual().start(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    lines.add(line);
                }
            } catch (Exception e) {
                // stream closed by the test
            } finally {
                lines.add(END_OF_STREAM);
            }
        });
    }

    public int statusCode() {
        return response.statusCode();
    }

    public String contentType() {
        return response.headers().firstValue("Content-Type").orElse("");
    }

    /**
     * Waits for the next line.
     *
     * @return the next line - {@link #END_OF_STREAM} once the stream ended, empty if no line arrived in time
     */
    public Optional<String> pollLine(Duration timeout) throws InterruptedException {
        return Optional.ofNullable(lines.poll(timeout.toMillis(), TimeUnit.MILLISECONDS));
    }

    public String nextLine() throws InterruptedException {
        return pollLine(readTimeout).orElseThrow(() -> new AssertionError("No line received within " + readTimeout));
    }

    public List<String> readUntilEnd() throws InterruptedException {
        List<String> result = new ArrayList<>();
        for (String line = nextLine(); !END_OF_STREAM.equals(line); line = nextLine()) {
            result.add(line);
        }
        return result;
    }

    @Override
    public void close() throws Exception {
        reader.interrupt();
        response.body().close();
    }
}
