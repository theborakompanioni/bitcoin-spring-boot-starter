package org.tbk.spring.lnurl.security.ui;

import org.htmlunit.Page;
import org.htmlunit.html.HtmlButton;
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
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.app3.LnurlAuthTestApplicationWithLoginPage;

import java.time.Duration;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.tbk.spring.lnurl.security.ui.LoginPageBrowser.*;

/**
 * Runs the script of the default login page in a headless browser against the whole security filter chain.
 */
@SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginPageBrowserTest {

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

    private static void assertLoggedInAs(Page page, SignedLnurlAuth signedLnurlAuth) {
        assertThat(page.getUrl().getPath(), is(LnurlAuthTestApplicationWithLoginPage.TARGET_URL));
        assertThat(page.getWebResponse().getStatusCode(), is(200));
        assertThat(SimpleLinkingKey.fromHex(page.getWebResponse().getContentAsString()), is(signedLnurlAuth.getLinkingKey()));
    }

    @Test
    void itShouldNavigateToTargetUrlAfterWalletSignedChallenge() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();

        // the browser keeps polling while the wallet has not signed the challenge yet
        await().atMost(Duration.ofSeconds(5)).until(() -> browser.sessionMigrationRequests() > 1);
        assertThat(browser.currentPage(), is(sameInstance(loginPage)));

        SignedLnurlAuth signedLnurlAuth = browser.signDisplayedChallenge(loginPage);
        browser.waitForScripts(ALL_ATTEMPTS_MILLIS);

        assertLoggedInAs(browser.currentPage(), signedLnurlAuth);
    }

    @Test
    void itShouldShowTimeoutAfterMaxAttempts() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();
        assertThat(isHidden(loginPage, "lnurl-auth-waiting"), is(false));
        assertThat(isHidden(loginPage, "lnurl-auth-timeout"), is(true));

        browser.waitForScripts(ALL_ATTEMPTS_MILLIS);

        assertThat(browser.currentPage(), is(sameInstance(loginPage)));
        assertThat(browser.sessionMigrationRequests(), is(LnurlAuthTestApplicationWithLoginPage.POLLING_OPTIONS.maxAttempts()));
        assertThat(isHidden(loginPage, "lnurl-auth-waiting"), is(true));
        assertThat(isHidden(loginPage, "lnurl-auth-timeout"), is(false));
        assertThat("event source closed on timeout", evaluate(loginPage, "window.fakeEventSources[0].closed"), is(true));
    }

    @Test
    void itShouldListenForAuthenticationEvents() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();

        assertThat(evaluate(loginPage, "window.fakeEventSources.length === 1"), is(true));
        assertThat(evaluate(loginPage, "window.fakeEventSources[0].url"), is(LnurlAuthConfigurer.DEFAULT_SESSION_EVENTS_URL));
    }

    @Test
    void itShouldShowNewChallengeWithoutOutdatedMessageOnTryAgain() throws Exception {
        HtmlPage loginPage = browser.open(LOGIN_PAGE + "?error");
        assertThat(loginPage.querySelector("[role=alert]"), is(notNullValue()));
        String lnurl = displayedLnurl(loginPage);
        browser.waitForScripts(ALL_ATTEMPTS_MILLIS);

        loginPage.<HtmlButton>getHtmlElementById("lnurl-auth-reload-button").click();
        await().atMost(Duration.ofSeconds(5)).until(() -> browser.currentPage() != loginPage);

        HtmlPage reloadedPage = (HtmlPage) browser.currentPage();
        assertThat(reloadedPage.getUrl().toString(), is(LOGIN_PAGE));
        assertThat(reloadedPage.querySelector("[role=alert]"), is(nullValue()));
        assertThat(displayedLnurl(reloadedPage), is(not(lnurl)));
    }

    @Test
    void itShouldIgnoreInvalidResponsesAndFollowFirstValidOne() throws Exception {
        browser.scriptSessionMigrationResponse(401, "application/json", "{}");
        browser.scriptSessionMigrationResponse(200, "text/html", "<html>not json</html>");
        browser.scriptSessionMigrationResponse(200, "application/json", "{\"status\": \"ERROR\", \"headers\": {\"location\": \"/wrong\"}}");
        browser.scriptSessionMigrationResponse(200, "application/json", "{\"status\": \"OK\", \"headers\": {}}");
        browser.scriptSessionMigrationResponse(302, "application/json", "{\"status\": \"OK\", \"headers\": {\"location\": \"/wrong\"}}");
        browser.scriptSessionMigrationResponse(200, "application/json", "{\"status\": \"OK\", \"headers\": {\"location\": \"/expected?a=b\"}}");

        browser.openLoginPage();
        browser.waitForScripts(ALL_ATTEMPTS_MILLIS);

        assertThat(browser.sessionMigrationRequests(), is(6));
        assertThat(browser.currentPage().getUrl().getPath(), is("/expected"));
        assertThat(browser.currentPage().getUrl().getQuery(), is("a=b"));
    }

    @Test
    void itShouldSendJsonAcceptHeader() throws Exception {
        browser.openLoginPage();
        await().atMost(Duration.ofSeconds(5)).until(() -> browser.sessionMigrationRequests() > 0);

        assertThat(browser.sessionMigrationAcceptHeaders(), everyItem(is("application/json")));
    }

    /**
     * HtmlUnit has no clipboard api and only pretends to copy - this only verifies the feedback of the button.
     */
    @Test
    void itShouldConfirmCopyAndRestoreButtonLabel() throws Exception {
        HtmlPage loginPage = browser.openLoginPage();
        HtmlButton copyButton = loginPage.getHtmlElementById("lnurl-auth-copy-button");

        copyButton.click();
        await().atMost(Duration.ofSeconds(5)).until(() -> "copied".equals(copyButton.getTextContent()));

        // a second click while the confirmation is shown must not make it permanent:
        // the label must stay "copy" after the timers of both clicks have run (1.5s each)
        copyButton.click();
        await().atMost(Duration.ofSeconds(5)).until(() -> "copy".equals(copyButton.getTextContent()));
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).until(() -> "copy".equals(copyButton.getTextContent()));
    }

    /**
     * Like tests of applications using the default login page: with the EventSource of HtmlUnit (a stub).
     */
    @Test
    void itShouldLoginWithEventSourceOfHtmlUnit() throws Exception {
        try (LoginPageBrowser plainBrowser = LoginPageBrowser.withEventSourceOfHtmlUnit(mockMvc)) {
            HtmlPage loginPage = plainBrowser.openLoginPage();
            SignedLnurlAuth signedLnurlAuth = plainBrowser.signDisplayedChallenge(loginPage);
            plainBrowser.waitForScripts(ALL_ATTEMPTS_MILLIS);

            assertLoggedInAs(plainBrowser.currentPage(), signedLnurlAuth);
        }
    }

    @Test
    void itShouldShowTimeoutWithEventSourceOfHtmlUnit() throws Exception {
        try (LoginPageBrowser plainBrowser = LoginPageBrowser.withEventSourceOfHtmlUnit(mockMvc)) {
            HtmlPage loginPage = plainBrowser.openLoginPage();
            plainBrowser.waitForScripts(ALL_ATTEMPTS_MILLIS);

            assertThat(isHidden(loginPage, "lnurl-auth-timeout"), is(false));
        }
    }
}
