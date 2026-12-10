package org.tbk.spring.lnurl.security.ui;

import org.htmlunit.Page;
import org.htmlunit.html.HtmlPage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLinkingKey;
import org.tbk.spring.lnurl.security.test.app3.LnurlAuthTestApplicationWithLoginPage;

import java.time.Duration;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.tbk.spring.lnurl.security.ui.LoginPageBrowser.evaluate;
import static org.tbk.spring.lnurl.security.ui.LoginPageBrowser.isHidden;

/**
 * Verifies that the login page migrates the session as soon as it receives the event "authenticated" -
 * polling is effectively disabled by a very long initial delay.
 */
@SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, properties = "test.polling.initial-delay=PT1H")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginPageEventsBrowserTest {
    // how long to wait before concluding that the page does not react
    private static final long NO_REACTION_WAIT_MILLIS = 500;

    @Autowired
    private MockMvc mockMvc;

    private LoginPageBrowser browser;

    @BeforeEach
    void setUp() {
        browser = LoginPageBrowser.withFakeEventSource(mockMvc);
    }

    @AfterEach
    void tearDown() {
        browser.close();
    }

    @Test
    void itShouldMigrateSessionOnAuthenticatedEvent() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();
        SignedLnurlAuth signedLnurlAuth = browser.signDisplayedChallenge(loginPage);

        // nothing happens without the event - polling has not started
        browser.waitForScripts(NO_REACTION_WAIT_MILLIS);
        assertThat(browser.currentPage(), is(loginPage));
        assertThat(browser.sessionMigrationRequests(), is(0));

        Object closedAfterEvent = evaluate(loginPage, """
                (function () {
                    const eventSource = window.fakeEventSources[0];
                    eventSource.emit('authenticated');
                    return eventSource.closed;
                })()
                """);
        assertThat("event source closed after event", closedAfterEvent, is(true));

        await().atMost(Duration.ofSeconds(5)).until(() -> browser.currentPage() != loginPage);
        assertThat(browser.sessionMigrationRequests(), is(1));

        Page targetPage = browser.currentPage();
        assertThat(targetPage.getUrl().getPath(), is(LnurlAuthTestApplicationWithLoginPage.TARGET_URL));
        assertThat(SimpleLinkingKey.fromHex(targetPage.getWebResponse().getContentAsString()), is(signedLnurlAuth.getLinkingKey()));
    }

    @Test
    void itShouldMigrateSessionOnlyOnceAtATime() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();

        // two triggers before the first request completes (like an event and a poll at the same time) share
        // one request: concurrent migrations would each run the session fixation protection.
        // the challenge is not signed, so no navigation cancels a second request
        evaluate(loginPage, """
                const eventSource = window.fakeEventSources[0];
                eventSource.emit('authenticated');
                eventSource.emit('authenticated');
                """);
        browser.waitForScripts(NO_REACTION_WAIT_MILLIS);

        assertThat(browser.sessionMigrationRequests(), is(1));
        assertThat(browser.currentPage(), is(loginPage));
    }

    @Test
    void itShouldKeepWaitingIfSessionCannotBeMigratedAfterEvent() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();

        // e.g. an event for an outdated challenge: the session migration fails and the page stays
        evaluate(loginPage, "window.fakeEventSources[0].emit('authenticated')");
        await().atMost(Duration.ofSeconds(5)).until(() -> browser.sessionMigrationRequests() == 1);
        browser.waitForScripts(NO_REACTION_WAIT_MILLIS);

        assertThat(browser.currentPage(), is(loginPage));
        assertThat(isHidden(loginPage, "lnurl-auth-waiting"), is(false));
    }
}
