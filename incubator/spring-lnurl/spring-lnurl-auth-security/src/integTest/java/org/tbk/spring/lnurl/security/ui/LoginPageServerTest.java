package org.tbk.spring.lnurl.security.ui;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLinkingKey;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.app3.LnurlAuthTestApplicationWithLoginPage;
import org.tbk.spring.lnurl.security.test.shared.HttpTestClient;

import java.net.http.HttpResponse;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;

/**
 * Runs the login flow of the default login page against a real server with real cookies.
 * Session fixation protection and error dispatches (e.g. after {@code sendError}) depend on the servlet container
 * and are not applied with MockMvc.
 */
@SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LoginPageServerTest {

    /**
     * Same flow with an entry point redirecting unauthenticated requests to the login page, as recommended in the readme.
     */
    @SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class, webEnvironment = WebEnvironment.RANDOM_PORT,
            properties = "test.login-page-entry-point=true")
    @ActiveProfiles("test")
    static class WithLoginPageEntryPointTest extends LoginPageServerTest {
    }

    @LocalServerPort
    private int port;

    @Test
    void itShouldLoginAndMigrateSession() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        HttpResponse<String> loginPage = client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL, "text/html");
        assertThat(loginPage.statusCode(), is(200));
        String sessionIdBeforeLogin = client.sessionId();
        assertThat(sessionIdBeforeLogin, is(notNullValue()));

        LnurlAuth lnurlAuth = parseLnurlAuth(loginPage.body());

        // the browser polls before the wallet signed the challenge: the request must be rejected
        // without redirecting to the login page - which would replace the k1 displayed to the user
        for (int i = 0; i < 2; i++) {
            HttpResponse<String> earlyMigration = client.get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL);
            assertThat(earlyMigration.statusCode(), is(401));
        }

        SignedLnurlAuth signedLnurlAuth = client.signWithNewWallet(lnurlAuth);

        HttpResponse<String> migration = client.get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL);
        assertThat(migration.statusCode(), is(200));
        assertThat(migration.body(), containsString(LnurlAuthTestApplicationWithLoginPage.TARGET_URL));

        assertThat("session id changed on login (session fixation protection)", client.sessionId(), is(not(sessionIdBeforeLogin)));

        HttpResponse<String> authenticated = client.get(LnurlAuthTestApplicationWithLoginPage.TARGET_URL);
        assertThat(authenticated.statusCode(), is(200));
        assertThat(SimpleLinkingKey.fromHex(authenticated.body()), is(signedLnurlAuth.getLinkingKey()));
    }
}
