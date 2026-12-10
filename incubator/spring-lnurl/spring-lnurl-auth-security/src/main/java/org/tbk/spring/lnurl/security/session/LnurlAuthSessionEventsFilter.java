package org.tbk.spring.lnurl.security.session;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.Assert;
import org.springframework.web.filter.GenericFilterBean;
import org.tbk.lnurl.auth.K1;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Objects.requireNonNull;

/**
 * Sends a browser the <a href="https://html.spec.whatwg.org/multipage/server-sent-events.html">Server-Sent Event</a>
 * {@code authenticated} once a wallet signed the {@code k1} in its session.
 *
 * <p>Responds with {@code 204 No Content} if the session has no {@code k1} or too many streams are open.
 * On connect, it checks via {@link LnurlAuthUserPairingService} whether the {@code k1} is already signed,
 * so reconnecting browsers also learn about logins handled by other instances.
 */
@Slf4j
public class LnurlAuthSessionEventsFilter extends GenericFilterBean {
    static final String AUTHENTICATED_EVENT = "event: authenticated\ndata: {}\n\n";

    // browsers reconnect after 3 seconds once the stream has been closed (e.g. on timeout)
    static final String RETRY_EVENT = "retry: 3000\n\n";

    private static final String EVENT_STREAM_CONTENT_TYPE = new MediaType("text", "event-stream", StandardCharsets.UTF_8).toString();

    private final RequestMatcher requestMatcher;

    private final LnurlAuthK1Repository k1Repository;

    private final LnurlAuthUserPairingService pairingService;

    private final LnurlAuthSessionEventsBroker broker;

    private final Duration timeout;

    public LnurlAuthSessionEventsFilter(RequestMatcher requestMatcher,
                                        LnurlAuthK1Repository k1Repository,
                                        LnurlAuthUserPairingService pairingService,
                                        LnurlAuthSessionEventsBroker broker,
                                        Duration timeout) {
        Assert.isTrue(timeout.isPositive(), "'timeout' must be positive");
        this.requestMatcher = requireNonNull(requestMatcher);
        this.k1Repository = requireNonNull(k1Repository);
        this.pairingService = requireNonNull(pairingService);
        this.broker = requireNonNull(broker);
        this.timeout = timeout;
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        if (request instanceof HttpServletRequest httpRequest
            && response instanceof HttpServletResponse httpResponse
            && requestMatcher.matches(httpRequest)) {
            handle(httpRequest, httpResponse);
        } else {
            chain.doFilter(request, response);
        }
    }

    private void handle(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Optional<K1> k1 = k1Repository.load(request);
        if (k1.isEmpty()) {
            response.setStatus(HttpStatus.NO_CONTENT.value());
            return;
        }

        response.setContentType(EVENT_STREAM_CONTENT_TYPE);
        response.setHeader("Cache-Control", "no-cache");
        // disable response buffering of reverse proxies (e.g. nginx)
        response.setHeader("X-Accel-Buffering", "no");

        if (isPaired(k1.get())) {
            write(response, AUTHENTICATED_EVENT);
            return;
        }

        if (!request.isAsyncSupported()) {
            // the client still learns about the authentication when reconnecting (or by polling)
            log.debug("Async requests are not supported - closing lnurl-auth event stream immediately");
            write(response, RETRY_EVENT);
            return;
        }

        AsyncContext asyncContext = request.startAsync(request, response);
        asyncContext.setTimeout(timeout.toMillis());

        EventStream stream = new EventStream(k1.get(), asyncContext);
        asyncContext.addListener(stream);
        if (!broker.subscribe(k1.get(), stream)) {
            log.debug("Too many open lnurl-auth event streams - rejecting request");
            response.setStatus(HttpStatus.NO_CONTENT.value());
            stream.close();
            return;
        }

        stream.send(RETRY_EVENT);

        // the wallet might have signed the k1 in the meantime - possibly before the stream was subscribed
        if (isPaired(k1.get())) {
            broker.notifyAuthenticated(k1.get());
        }
    }

    private boolean isPaired(K1 k1) {
        try {
            return pairingService.findPairedUserByK1(k1).isPresent();
        } catch (RuntimeException e) {
            log.warn("Could not look up paired user for k1: {}", e.getMessage());
            return false;
        }
    }

    @SuppressFBWarnings(value = "XSS_SERVLET", justification = "only the constant events of this class are written")
    private static void write(ServletResponse response, String event) throws IOException {
        response.getWriter().write(event);
        response.flushBuffer();
    }

    /**
     * An open event stream - completed after the event {@code authenticated}, on timeout, on error or on close.
     */
    private final class EventStream implements LnurlAuthSessionEventsBroker.Subscriber, AsyncListener {
        private final K1 k1;
        private final AsyncContext asyncContext;
        private final AtomicBoolean completed = new AtomicBoolean();

        private EventStream(K1 k1, AsyncContext asyncContext) {
            this.k1 = k1;
            this.asyncContext = asyncContext;
        }

        @Override
        public void sendAuthenticated() {
            send(AUTHENTICATED_EVENT);
            close();
        }

        // synchronized with 'send': the response must not be completed while an event is being written
        @Override
        public synchronized void close() {
            if (markCompleted()) {
                try {
                    asyncContext.complete();
                } catch (IllegalStateException e) {
                    // already completed by the container
                }
            }
        }

        synchronized void send(String event) {
            if (completed.get()) {
                return;
            }
            try {
                write(asyncContext.getResponse(), event);
            } catch (IOException | IllegalStateException e) {
                log.debug("Could not write to lnurl-auth event stream: {}", e.getMessage());
                close();
            }
        }

        @Override
        public void onTimeout(AsyncEvent event) {
            close();
        }

        @Override
        public void onError(AsyncEvent event) {
            close();
        }

        @Override
        public synchronized void onComplete(AsyncEvent event) {
            markCompleted();
        }

        private boolean markCompleted() {
            if (completed.compareAndSet(false, true)) {
                broker.unsubscribe(k1, this);
                return true;
            }
            return false;
        }

        @Override
        public void onStartAsync(AsyncEvent event) {
            // nothing to do
        }
    }
}
