package org.tbk.spring.lnurl.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.spring.lnurl.security.session.HttpSessionLnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.session.LnurlAuthSessionToken;
import org.tbk.spring.lnurl.security.test.app1.LnurlAuthTestApplication;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = LnurlAuthTestApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@RecordApplicationEvents
class LnurlSessionAuthenticationFilterTest {

    @Autowired
    private K1Manager k1Manager;

    @Autowired
    private LnurlAuthUserPairingService pairingService;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationEvents applicationEvents;

    /**
     * Creates a k1 and pairs it with a new wallet - like the wallet endpoint does.
     */
    private SignedLnurlAuth pairedChallenge() {
        SignedLnurlAuth signedLnurlAuth = TestWallets.random().authorize(SimpleLnurlAuth.create(URI.create("https://localhost"), k1Manager.create()));
        pairingService.pairUserWithK1(signedLnurlAuth);
        return signedLnurlAuth;
    }

    private void assertAuthenticationSuccessEvent(SignedLnurlAuth signedLnurlAuth) {
        AuthenticationSuccessEvent authenticationSuccessEvent = applicationEvents
                .stream(AuthenticationSuccessEvent.class)
                .findFirst()
                .orElseThrow(() -> new AssertionError("No AuthenticationSuccessEvent received"));

        LnurlAuthSessionToken sessionToken = assertInstanceOf(LnurlAuthSessionToken.class, authenticationSuccessEvent.getAuthentication());
        assertThat(sessionToken.getK1(), is(signedLnurlAuth.getK1()));
        UserDetails user = assertInstanceOf(UserDetails.class, sessionToken.getPrincipal());
        assertThat(user.getUsername(), is(signedLnurlAuth.getLinkingKey().toHex()));
    }

    @Test
    void itShouldRespondWithUnauthorizedWithoutK1InSession() throws Exception {
        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(content().bytes(new byte[0]));

        // success/failure events are published by the `AuthenticationManager` - which is not invoked without a k1
        assertThat(applicationEvents.stream(AbstractAuthenticationFailureEvent.class).count(), is(0L));
        assertThat(applicationEvents.stream(AuthenticationSuccessEvent.class).count(), is(0L));
    }

    @Test
    void itShouldRedirectBrowserAfterLogin() throws Exception {
        SignedLnurlAuth signedLnurlAuth = pairedChallenge();

        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)
                        .sessionAttr(HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME, signedLnurlAuth.getK1().toHex()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/"))
                .andExpect(content().bytes(new byte[0]));

        assertAuthenticationSuccessEvent(signedLnurlAuth);
    }

    @Test
    void itShouldRespondWithLocationToXhrAfterLogin() throws Exception {
        SignedLnurlAuth signedLnurlAuth = pairedChallenge();

        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)
                        .sessionAttr(HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME, signedLnurlAuth.getK1().toHex())
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("OK")))
                .andExpect(jsonPath("$.headers.location").value("/"));

        assertAuthenticationSuccessEvent(signedLnurlAuth);
    }

    @Test
    void itShouldRespondWithUnauthorizedIfK1IsNotPairedYet() throws Exception {
        K1 k1 = k1Manager.create();

        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)
                        .sessionAttr(HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME, k1.toHex()))
                .andExpect(status().isUnauthorized());

        assertThat(applicationEvents.stream(AuthenticationSuccessEvent.class).count(), is(0L));
    }
}
