package org.tbk.spring.lnurl.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.spring.lnurl.security.test.shared.LnurlAuthTestConfig;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that all endpoints are served at their configured paths.
 */
@SpringBootTest(classes = LnurlAuthConfigurerEndpointsTest.TestApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LnurlAuthConfigurerEndpointsTest {
    private static final String WALLET_PATH = "/custom/wallet";
    private static final String EVENTS_PATH = "/custom/events";
    private static final String SESSION_PATH = "/custom/session";
    private static final String LOGIN_PAGE_PATH = "/custom/login";

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import(LnurlAuthTestConfig.class)
    static class TestApplication {
        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, K1Manager k1Manager, LnurlAuthUserPairingService pairingService,
                                                LnurlAuthFactory lnurlAuthFactory) {
            return http
                    .with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> lnurlAuth
                            .loginPageEndpoint(it -> it.lnurlAuthFactory(lnurlAuthFactory).baseUri(LOGIN_PAGE_PATH))
                            .walletEndpoint(it -> it.baseUri(WALLET_PATH))
                            .sessionEndpoint(it -> it.baseUri(SESSION_PATH))
                            .sessionEventsEndpoint(it -> it.baseUri(EVENTS_PATH)))
                    .build();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private K1Manager k1Manager;

    @Test
    void itShouldMatchWalletEndpoint() throws Exception {
        SignedLnurlAuth signed = TestWallets.random().authorize(SimpleLnurlAuth.create(
                URI.create("https://localhost" + WALLET_PATH), k1Manager.create()));

        mockMvc.perform(get(signed.toLnurl().toUri()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));
    }

    @Test
    void itShouldMatchSessionEndpoint() throws Exception {
        // handled by the session filter: 401 without k1 (an unhandled request would not be)
        mockMvc.perform(get(SESSION_PATH))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void itShouldMatchSessionEventsEndpoint() throws Exception {
        // handled by the events filter: 204 without k1 (an unhandled request would not be)
        mockMvc.perform(get(EVENTS_PATH))
                .andExpect(status().isNoContent());
    }

    @Test
    void itShouldServeLoginPageLinkingConfiguredEndpoints() throws Exception {
        mockMvc.perform(get(LOGIN_PAGE_PATH))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(LOGIN_PAGE_PATH + "?script=default")))
                .andExpect(content().string(containsString("data-login-url=\"" + LOGIN_PAGE_PATH + "\"")))
                .andExpect(content().string(containsString("data-session-migration-url=\"" + SESSION_PATH + "\"")))
                .andExpect(content().string(containsString("data-session-events-url=\"" + EVENTS_PATH + "\"")));
    }
}
