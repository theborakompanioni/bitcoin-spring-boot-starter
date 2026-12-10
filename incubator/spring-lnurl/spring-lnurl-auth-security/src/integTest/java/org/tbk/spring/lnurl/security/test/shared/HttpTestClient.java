package org.tbk.spring.lnurl.security.test.shared;

import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

/**
 * A http client for a server started on a random port, with its own cookies - like a browser.
 * Redirects are not followed.
 */
public final class HttpTestClient {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final int port;
    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder()
            .cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public HttpTestClient(int port) {
        this.port = port;
    }

    private URI uri(String pathAndQuery) {
        return URI.create("http://localhost:" + port + pathAndQuery);
    }

    public HttpResponse<String> get(String pathAndQuery) throws Exception {
        return get(pathAndQuery, "application/json");
    }

    public HttpResponse<String> get(String pathAndQuery, String accept) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(pathAndQuery))
                .header("Accept", accept)
                .timeout(TIMEOUT)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Opens the event stream of the session events endpoint.
     *
     * @return the stream - must be closed by the caller
     */
    public ServerSentEventStream openEventStream() throws Exception {
        // no request timeout: it would also apply to reading the body
        HttpRequest request = HttpRequest.newBuilder(uri(LnurlAuthConfigurer.DEFAULT_SESSION_EVENTS_URL))
                .header("Accept", "text/event-stream")
                .GET()
                .build();
        return new ServerSentEventStream(client.send(request, HttpResponse.BodyHandlers.ofInputStream()), TIMEOUT);
    }

    /**
     * Signs the challenge with a new wallet and calls the wallet endpoint - like a wallet does.
     *
     * @param lnurlAuth the challenge
     * @return the signed challenge
     */
    public SignedLnurlAuth signWithNewWallet(LnurlAuth lnurlAuth) throws Exception {
        SignedLnurlAuth signed = TestWallets.random().authorize(lnurlAuth);
        URI walletUri = signed.toLnurl().toUri();
        HttpResponse<String> response = get(walletUri.getRawPath() + "?" + walletUri.getRawQuery());
        assertThat(response.statusCode(), is(200));
        return signed;
    }

    public String sessionId() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(it -> "JSESSIONID".equals(it.getName()))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse(null);
    }
}
