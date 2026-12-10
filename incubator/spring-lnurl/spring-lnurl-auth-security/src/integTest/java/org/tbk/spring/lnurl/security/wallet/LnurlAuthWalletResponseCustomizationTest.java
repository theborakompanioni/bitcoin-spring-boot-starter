package org.tbk.spring.lnurl.security.wallet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.shared.LnurlAuthTestConfig;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that the response of the wallet endpoint can be customized as described in the readme.
 */
@SpringBootTest(classes = LnurlAuthWalletResponseCustomizationTest.TestApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LnurlAuthWalletResponseCustomizationTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import(LnurlAuthTestConfig.class)
    static class TestApplication {
        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, K1Manager k1Manager, LnurlAuthUserPairingService pairingService) {
            return http
                    .with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> lnurlAuth
                            .withObjectPostProcessor(new ObjectPostProcessor<LnurlAuthWalletAuthenticationFilter>() {
                                @Override
                                public <O extends LnurlAuthWalletAuthenticationFilter> O postProcess(O filter) {
                                    filter.setAuthenticationSuccessHandler((request, response, authentication) ->
                                            response.getWriter().write("custom success"));
                                    filter.setAuthenticationFailureHandler((request, response, exception) -> {
                                        response.setStatus(400);
                                        response.getWriter().write("custom failure");
                                    });
                                    return filter;
                                }
                            }))
                    .build();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private K1Manager k1Manager;

    @Test
    void itShouldRespondWithCustomSuccessResponse() throws Exception {
        SignedLnurlAuth signed = TestWallets.random().authorize(SimpleLnurlAuth.create(
                URI.create("https://localhost" + LnurlAuthConfigurer.DEFAULT_WALLET_LOGIN_URL), k1Manager.create()));

        mockMvc.perform(get(signed.toLnurl().toUri()))
                .andExpect(status().isOk())
                .andExpect(content().string("custom success"));
    }

    @Test
    void itShouldRespondWithCustomFailureResponse() throws Exception {
        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_WALLET_LOGIN_URL))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("custom failure"));
    }
}
