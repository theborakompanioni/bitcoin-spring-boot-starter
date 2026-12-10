package org.tbk.spring.lnurl.security.ui;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.app3.LnurlAuthTestApplicationWithLoginPage;
import org.tbk.spring.lnurl.security.test.shared.HttpTestClient;
import org.tbk.spring.lnurl.security.test.shared.ServerSentEventStream;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;
import static org.tbk.spring.lnurl.security.test.shared.ServerSentEventStream.END_OF_STREAM;

/**
 * Verifies the Server-Sent Events endpoint against a real server: the servlet container handles the async request,
 * its timeout and the streaming of the response.
 */
@SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SessionEventsServerTest {
    // how long to wait before concluding that no event is sent
    private static final Duration NO_EVENT_WAIT = Duration.ofMillis(500);

    @SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, webEnvironment = WebEnvironment.RANDOM_PORT,
            properties = "test.session-events.timeout=PT0.5S")
    @ActiveProfiles("test")
    static class TimeoutTest {
        @LocalServerPort
        private int port;

        @Test
        void itShouldCloseStreamAfterTimeout() throws Exception {
            HttpTestClient client = new HttpTestClient(port);
            client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL);

            try (ServerSentEventStream stream = client.openEventStream()) {
                assertThat(stream.statusCode(), is(200));
                assertThat(stream.readUntilEnd(), contains("retry: 3000", ""));
            }
        }
    }

    /**
     * Open streams must not delay a graceful shutdown until they time out.
     */
    @SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, webEnvironment = WebEnvironment.RANDOM_PORT,
            properties = "test.session-events.timeout=PT1M")
    @ActiveProfiles("test")
    @DirtiesContext
    static class ShutdownTest {
        @LocalServerPort
        private int port;

        @Autowired
        private ConfigurableApplicationContext applicationContext;

        @Test
        void itShouldCloseStreamsWhenContextIsClosed() throws Exception {
            HttpTestClient client = new HttpTestClient(port);
            client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL);

            try (ServerSentEventStream stream = client.openEventStream()) {
                assertThat(stream.nextLine(), is("retry: 3000"));
                assertThat(stream.nextLine(), is(""));

                // published first when the context is closed - before the web server is stopped
                applicationContext.publishEvent(new ContextClosedEvent(applicationContext));

                // well before the configured timeout of 1 minute
                assertThat(stream.pollLine(Duration.ofSeconds(5)), is(Optional.of(END_OF_STREAM)));
            }
        }
    }

    @SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, webEnvironment = WebEnvironment.RANDOM_PORT,
            properties = "test.session-events.enabled=false")
    @ActiveProfiles("test")
    static class DisabledTest {
        @LocalServerPort
        private int port;

        @Test
        void itShouldNotServeEventsAndLoginPageShouldOnlyPoll() throws Exception {
            HttpTestClient client = new HttpTestClient(port);
            HttpResponse<String> loginPage = client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL);
            assertThat(loginPage.body(), containsString("data-session-events-url=\"\""));

            try (ServerSentEventStream stream = client.openEventStream()) {
                assertThat("handled like any other protected resource", stream.statusCode(), is(403));
            }
        }
    }

    @LocalServerPort
    private int port;

    private final List<ServerSentEventStream> streams = new ArrayList<>();

    @AfterEach
    void tearDown() throws Exception {
        for (ServerSentEventStream stream : streams) {
            stream.close();
        }
    }

    private ServerSentEventStream open(HttpTestClient client) throws Exception {
        ServerSentEventStream stream = client.openEventStream();
        streams.add(stream);
        return stream;
    }

    @Test
    void itShouldRespondWithNoContentWithoutChallenge() throws Exception {
        try (ServerSentEventStream stream = new HttpTestClient(port).openEventStream()) {
            assertThat(stream.statusCode(), is(204));
        }
    }

    @Test
    void itShouldSendEventOnceWalletSignedChallenge() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());

        ServerSentEventStream stream = open(client);
        assertThat(stream.statusCode(), is(200));
        assertThat(stream.contentType(), startsWith("text/event-stream"));
        assertThat(stream.nextLine(), is("retry: 3000"));
        assertThat(stream.nextLine(), is(""));

        client.signWithNewWallet(lnurlAuth);

        assertThat(stream.readUntilEnd(), contains("event: authenticated", "data: {}", ""));

        HttpResponse<String> migration = client.get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL);
        assertThat(migration.statusCode(), is(200));
        assertThat(migration.body(), containsString(LnurlAuthTestApplicationWithLoginPage.TARGET_URL));
    }

    @Test
    void itShouldNotifyAllOpenStreamsOfSession() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());

        ServerSentEventStream stream1 = open(client);
        ServerSentEventStream stream2 = open(client);
        assertThat(stream1.nextLine(), is("retry: 3000"));
        assertThat(stream2.nextLine(), is("retry: 3000"));

        client.signWithNewWallet(lnurlAuth);

        assertThat(stream1.readUntilEnd(), hasItem("event: authenticated"));
        assertThat(stream2.readUntilEnd(), hasItem("event: authenticated"));
    }

    @Test
    void itShouldNotNotifyOtherSessions() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        HttpTestClient otherClient = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());
        otherClient.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL);

        ServerSentEventStream otherStream = open(otherClient);
        assertThat(otherStream.nextLine(), is("retry: 3000"));
        assertThat(otherStream.nextLine(), is(""));

        client.signWithNewWallet(lnurlAuth);

        assertThat(otherStream.pollLine(NO_EVENT_WAIT), is(Optional.empty()));
    }

    @Test
    void itShouldSendEventImmediatelyIfChallengeIsAlreadySigned() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());
        client.signWithNewWallet(lnurlAuth);

        try (ServerSentEventStream stream = client.openEventStream()) {
            assertThat(stream.readUntilEnd(), contains("event: authenticated", "data: {}", ""));
        }
    }

    @Test
    void itShouldRespondWithNoContentAfterLogin() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());
        client.signWithNewWallet(lnurlAuth);
        assertThat(client.get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL).statusCode(), is(200));

        // the k1 is removed from the session on login - browsers stop reconnecting on 204
        try (ServerSentEventStream stream = client.openEventStream()) {
            assertThat(stream.statusCode(), is(204));
        }
    }
}
