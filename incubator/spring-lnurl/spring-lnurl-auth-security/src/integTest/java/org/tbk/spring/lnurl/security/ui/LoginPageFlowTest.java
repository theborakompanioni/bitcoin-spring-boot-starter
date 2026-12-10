package org.tbk.spring.lnurl.security.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.web.WebAttributes;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLinkingKey;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.session.HttpSessionLnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.test.app3.LnurlAuthTestApplicationWithLoginPage;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;


import static java.util.Objects.requireNonNull;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.authenticatedSession;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;

/**
 * Tests the server side of the default login page through the whole security filter chain.
 */
@SpringBootTest(classes = LnurlAuthTestApplicationWithLoginPage.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LoginPageFlowTest {
    private static final String LOGIN_PAGE_URL = LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL;
    private static final String K1_KEY = HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME;


    @Autowired
    private MockMvc mockMvc;

    private static MockHttpSession session(MvcResult result) {
        return (MockHttpSession) requireNonNull(result.getRequest().getSession(false), "session must exist");
    }

    @Test
    void itShouldStoreK1OfDisplayedLnurlInSession() throws Exception {
        MvcResult result = mockMvc.perform(get(LOGIN_PAGE_URL))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andReturn();

        LnurlAuth lnurlAuth = parseLnurlAuth(result.getResponse().getContentAsString());

        assertThat(session(result).getAttribute(K1_KEY), is(lnurlAuth.getK1().toHex()));
    }

    @Test
    void itShouldRenderLoginPageAfterLogoutAndOnError() throws Exception {
        for (String url : new String[]{LOGIN_PAGE_URL + "?logout", LOGIN_PAGE_URL + "?error"}) {
            MvcResult result = mockMvc.perform(get(url))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                    .andReturn();

            LnurlAuth lnurlAuth = parseLnurlAuth(result.getResponse().getContentAsString());
            assertThat(url, session(result).getAttribute(K1_KEY), is(lnurlAuth.getK1().toHex()));
        }
    }

    @Test
    void itShouldNotStoreK1ForAuthenticatedUser() throws Exception {
        MockHttpSession authenticatedSession = authenticatedSession("alice");

        mockMvc.perform(get(LOGIN_PAGE_URL).session(authenticatedSession))
                .andExpect(status().isOk());

        assertThat(authenticatedSession.getAttribute(K1_KEY), is(nullValue()));
    }

    @Test
    void itShouldServeScriptAndStylesheet() throws Exception {
        mockMvc.perform(get(LOGIN_PAGE_URL).queryParam("script", "default"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("XMLHttpRequest")))
                .andExpect(content().contentTypeCompatibleWith("text/javascript"));

        mockMvc.perform(get(LOGIN_PAGE_URL).queryParam("stylesheet", "default"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/css"));
    }


    @Test
    void itShouldRenderConfiguredPollingOptions() throws Exception {
        mockMvc.perform(get(LOGIN_PAGE_URL))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-session-migration-url=\"" + LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL + "\"")))
                .andExpect(content().string(containsString("data-initial-delay=\"50\"")))
                .andExpect(content().string(containsString("data-polling-interval=\"100\"")))
                .andExpect(content().string(containsString("data-max-attempts=\"20\"")));
    }

    @Test
    void itShouldPrefixUrlsWithContextPath() throws Exception {
        mockMvc.perform(get("/app" + LOGIN_PAGE_URL).contextPath("/app"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/app" + LOGIN_PAGE_URL + "?stylesheet=default\"")))
                .andExpect(content().string(containsString("src=\"/app" + LOGIN_PAGE_URL + "?script=default\"")))
                .andExpect(content().string(containsString("data-session-migration-url=\"/app" + LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL + "\"")));
    }

    @Test
    void itShouldRenderLoginPageWithUnrelatedQueryParameters() throws Exception {
        MvcResult result = mockMvc.perform(get(LOGIN_PAGE_URL).queryParam("utm_source", "test"))
                .andExpect(status().isOk())
                .andReturn();

        parseLnurlAuth(result.getResponse().getContentAsString());
    }

    @Test
    void itShouldShowAuthenticationErrorOnlyOnce() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(WebAttributes.AUTHENTICATION_EXCEPTION, new BadCredentialsException("<b>Invalid signature</b>"));

        mockMvc.perform(get(LOGIN_PAGE_URL).queryParam("error", "").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">&lt;b&gt;Invalid signature&lt;/b&gt;</p>")));

        assertThat(session.getAttribute(WebAttributes.AUTHENTICATION_EXCEPTION), is(nullValue()));

        mockMvc.perform(get(LOGIN_PAGE_URL).queryParam("error", "").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"alert\">Login failed. Please try again.</p>")))
                .andExpect(content().string(not(containsString("Invalid signature"))));
    }

    @Test
    void itShouldNotShowAuthenticationErrorWithoutErrorParameter() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(WebAttributes.AUTHENTICATION_EXCEPTION, new BadCredentialsException("Invalid signature"));

        mockMvc.perform(get(LOGIN_PAGE_URL).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("role=\"alert\""))));
    }

    @Test
    void itShouldShowLogoutNotice() throws Exception {
        mockMvc.perform(get(LOGIN_PAGE_URL).queryParam("logout", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("role=\"status\">You have been logged out.</p>")));
    }

    @Test
    void itShouldNotShowChallengeToAuthenticatedUser() throws Exception {
        mockMvc.perform(get(LOGIN_PAGE_URL).session(authenticatedSession("alice")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You are successfully logged in.")))
                .andExpect(content().string(not(containsString("lnurl1"))))
                .andExpect(content().string(not(containsString("<script"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-hex", "00", ""})
    void itShouldRejectSessionMigrationWithInvalidK1InSession(String value) throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME, value);

        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL).session(session).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void itShouldRejectSessionMigrationWithNonTextK1InSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME, 42);

        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL).session(session).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void itShouldLoginWithDefaultLoginPage() throws Exception {
        // 1. browser loads the login page
        MvcResult loginPageResult = mockMvc.perform(get(LOGIN_PAGE_URL))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = session(loginPageResult);
        LnurlAuth lnurlAuth = parseLnurlAuth(loginPageResult.getResponse().getContentAsString());

        // 2. browser polls - wallet has not signed yet
        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)
                        .session(session)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        // 3. wallet signs the k1
        SignedLnurlAuth signedLnurlAuth = TestWallets.random().authorize(lnurlAuth);
        mockMvc.perform(get(signedLnurlAuth.toLnurl().toUri()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("OK")));

        // 4. browser polls again - session is migrated and the target url returned
        MvcResult migrateResult = mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)
                        .session(session)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("OK")))
                .andExpect(jsonPath("$.headers.location", is(LnurlAuthTestApplicationWithLoginPage.TARGET_URL)))
                .andReturn();

        MockHttpSession migratedSession = session(migrateResult);
        // session fixation protection depends on the servlet container - see LoginPageServerTest
        assertThat("k1 is removed after login", migratedSession.getAttribute(K1_KEY), is(nullValue()));

        // 5. user is logged in
        MvcResult authenticatedResult = mockMvc.perform(get(LnurlAuthTestApplicationWithLoginPage.TARGET_URL)
                        .session(migratedSession))
                .andExpect(status().isOk())
                .andReturn();

        assertThat(SimpleLinkingKey.fromHex(authenticatedResult.getResponse().getContentAsString()),
                is(signedLnurlAuth.getLinkingKey()));
    }
}
