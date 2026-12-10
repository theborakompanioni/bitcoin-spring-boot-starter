package org.tbk.spring.lnurl.security.ui;

import org.htmlunit.Page;
import org.htmlunit.WebClient;
import org.htmlunit.WebRequest;
import org.htmlunit.WebResponse;
import org.htmlunit.WebResponseData;
import org.htmlunit.html.HtmlInput;
import org.htmlunit.html.HtmlPage;
import org.htmlunit.util.NameValuePair;
import org.htmlunit.util.WebConnectionWrapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.htmlunit.MockMvcWebClientBuilder;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.SimpleLnurl;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A headless browser running the default login page against the security filter chain via MockMvc.
 * Any error in a script fails the test.
 *
 * <p>Records the requests to the session migration endpoint and can answer them with scripted responses.
 * The EventSource of HtmlUnit (a stub that never connects) is replaced by a fake that lets tests send events
 * to the page - unless created with {@link #withEventSourceOfHtmlUnit(MockMvc)}.
 */
final class LoginPageBrowser implements AutoCloseable {
    static final String LOGIN_PAGE = "http://localhost" + LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL;

    // initial delay + max attempts * interval of the test application, with plenty of headroom
    static final long ALL_ATTEMPTS_MILLIS = 10_000;

    private static final String FAKE_EVENT_SOURCE = readResource("fake-event-source.js");

    private final MockMvc mockMvc;
    private final WebClient webClient;
    private final boolean fakeEventSource;

    private final List<String> sessionMigrationAcceptHeaders = new CopyOnWriteArrayList<>();

    // responses for the session migration endpoint - if empty, requests are passed to the application
    private final Queue<WebResponseData> scriptedSessionMigrationResponses = new ConcurrentLinkedQueue<>();

    static LoginPageBrowser withFakeEventSource(MockMvc mockMvc) {
        return new LoginPageBrowser(mockMvc, true);
    }

    static LoginPageBrowser withEventSourceOfHtmlUnit(MockMvc mockMvc) {
        return new LoginPageBrowser(mockMvc, false);
    }

    private LoginPageBrowser(MockMvc mockMvc, boolean fakeEventSource) {
        this.mockMvc = mockMvc;
        this.fakeEventSource = fakeEventSource;
        this.webClient = MockMvcWebClientBuilder.mockMvcSetup(mockMvc).build();
        this.webClient.getOptions().setThrowExceptionOnScriptError(true);
        this.webClient.setWebConnection(new WebConnectionWrapper(webClient.getWebConnection()) {
            @Override
            public WebResponse getResponse(WebRequest request) throws IOException {
                return intercept(request, super::getResponse);
            }
        });
    }

    @FunctionalInterface
    private interface Connection {
        WebResponse getResponse(WebRequest request) throws IOException;
    }

    private WebResponse intercept(WebRequest request, Connection connection) throws IOException {
        if (LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL.equals(request.getUrl().getPath())) {
            sessionMigrationAcceptHeaders.add(request.getAdditionalHeaders().get("Accept"));
            WebResponseData scripted = scriptedSessionMigrationResponses.poll();
            if (scripted != null) {
                return new WebResponse(scripted, request, 0);
            }
        }
        WebResponse response = connection.getResponse(request);
        if (fakeEventSource && "script=default".equals(request.getUrl().getQuery())) {
            byte[] body = (FAKE_EVENT_SOURCE + response.getContentAsString()).getBytes(StandardCharsets.UTF_8);
            return new WebResponse(new WebResponseData(body, response.getStatusCode(), response.getStatusMessage(),
                    response.getResponseHeaders()), request, 0);
        }
        return response;
    }

    HtmlPage open(String url) throws IOException {
        return webClient.getPage(url);
    }

    HtmlPage openLoginPage() throws IOException {
        return open(LOGIN_PAGE);
    }

    Page currentPage() {
        return webClient.getCurrentWindow().getEnclosedPage();
    }

    /**
     * Waits until all scripts have finished - polling finishes after the configured number of attempts.
     */
    void waitForScripts(long timeoutMillis) {
        webClient.waitForBackgroundJavaScript(timeoutMillis);
    }

    int sessionMigrationRequests() {
        return sessionMigrationAcceptHeaders.size();
    }

    List<String> sessionMigrationAcceptHeaders() {
        return List.copyOf(sessionMigrationAcceptHeaders);
    }

    void scriptSessionMigrationResponse(int status, String contentType, String body) {
        scriptedSessionMigrationResponses.add(new WebResponseData(body.getBytes(StandardCharsets.UTF_8), status, "",
                List.of(new NameValuePair("Content-Type", contentType))));
    }

    /**
     * Signs the challenge displayed on the page with a new wallet and calls the wallet endpoint - like a wallet does.
     */
    SignedLnurlAuth signDisplayedChallenge(HtmlPage loginPage) throws Exception {
        SignedLnurlAuth signed = TestWallets.random().authorize(SimpleLnurlAuth.parse(SimpleLnurl.fromBech32(displayedLnurl(loginPage))));
        mockMvc.perform(get(signed.toLnurl().toUri()))
                .andExpect(status().isOk());
        return signed;
    }

    static String displayedLnurl(HtmlPage loginPage) {
        return loginPage.<HtmlInput>getHtmlElementById("lnurl-auth-lnurl-input").getValue();
    }

    static boolean isHidden(HtmlPage page, String elementId) {
        return page.getElementById(elementId).hasAttribute("hidden");
    }

    /**
     * Executes the script on the page and returns its result.
     */
    static Object evaluate(HtmlPage page, String script) {
        return page.executeJavaScript(script).getJavaScriptResult();
    }

    @Override
    public void close() {
        webClient.close();
    }

    private static String readResource(String name) {
        try {
            return new ClassPathResource(name, LoginPageBrowser.class).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
