package org.tbk.spring.lnurl.security.wallet;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.event.InteractiveAuthenticationSuccessEvent;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.shared.HttpTestClient;
import org.tbk.spring.lnurl.security.test.shared.LnurlAuthTestConfig;
import org.tbk.spring.lnurl.security.test.shared.ServerSentEventStream;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;

/**
 * Failing event listeners must neither change the wallet response nor stop the event stream.
 */
@SpringBootTest(classes = LnurlAuthWalletFailingListenerTest.TestApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LnurlAuthWalletFailingListenerTest {

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import(LnurlAuthTestConfig.class)
    static class TestApplication {
        @Bean
        ApplicationListener<LnurlAuthWalletActionEvent> failingWalletActionListener() {
            return event -> {
                throw new IllegalStateException("test");
            };
        }

        @Bean
        ApplicationListener<InteractiveAuthenticationSuccessEvent> failingInteractiveSuccessListener() {
            return event -> {
                throw new IllegalStateException("test");
            };
        }

        // the listeners are injected, so they are registered before the listener of the event stream
        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, K1Manager k1Manager, LnurlAuthUserPairingService pairingService,
                                                LnurlAuthFactory lnurlAuthFactory,
                                                ApplicationListener<LnurlAuthWalletActionEvent> failingWalletActionListener,
                                                ApplicationListener<InteractiveAuthenticationSuccessEvent> failingInteractiveSuccessListener) {
            return http
                    .authorizeHttpRequests(it -> it.anyRequest().authenticated())
                    .with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> lnurlAuth
                            .loginPageEndpoint(it -> it.lnurlAuthFactory(lnurlAuthFactory)))
                    .build();
        }
    }

    @LocalServerPort
    private int port;

    @Test
    void itShouldRespondWithOkAndNotifyEventStream() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());

        try (ServerSentEventStream stream = client.openEventStream()) {
            assertThat(stream.nextLine(), is("retry: 3000"));
            assertThat(stream.nextLine(), is(""));

            // asserts the wallet response
            client.signWithNewWallet(lnurlAuth);

            assertThat(stream.readUntilEnd(), contains("event: authenticated", "data: {}", ""));
        }
    }
}
