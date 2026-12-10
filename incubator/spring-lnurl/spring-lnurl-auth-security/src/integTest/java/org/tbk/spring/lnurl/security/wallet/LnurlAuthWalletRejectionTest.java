package org.tbk.spring.lnurl.security.wallet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.auth.SimpleK1Manager;
import org.tbk.lnurl.auth.SimpleLnurlAuthFactory;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.test.shared.HttpTestClient;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;

/**
 * A wallet is rejected by throwing from {@link LnurlAuthUserPairingService#pairUserWithK1} or by returning a
 * locked, disabled or expired user - as the readme describes.
 */
@SpringBootTest(classes = LnurlAuthWalletRejectionTest.TestApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LnurlAuthWalletRejectionTest {
    private static final AtomicReference<UserDetails> PAIRED_USER = new AtomicReference<>();

    private static final AtomicBoolean THROW_ON_PAIRING = new AtomicBoolean();

    private static final Map<K1, UserDetails> PAIRED = new ConcurrentHashMap<>();

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableWebSecurity
    static class TestApplication {
        @Bean
        SimpleK1Manager k1Manager() {
            return new SimpleK1Manager();
        }

        @Bean
        LnurlAuthFactory lnurlAuthFactory(K1Manager k1Manager) {
            return new SimpleLnurlAuthFactory(URI.create("https://localhost" + LnurlAuthConfigurer.DEFAULT_WALLET_LOGIN_URL), k1Manager);
        }

        @Bean
        LnurlAuthUserPairingService rejectingPairingService() {
            return new LnurlAuthUserPairingService() {
                @Override
                public UserDetails pairUserWithK1(SignedLnurlAuth auth) {
                    if (THROW_ON_PAIRING.get()) {
                        throw new IllegalStateException("wallet is banned");
                    }
                    PAIRED.put(auth.getK1(), PAIRED_USER.get());
                    return PAIRED_USER.get();
                }

                @Override
                public Optional<UserDetails> findPairedUserByK1(K1 k1) {
                    return Optional.ofNullable(PAIRED.get(k1));
                }
            };
        }

        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, K1Manager k1Manager, LnurlAuthUserPairingService pairingService,
                                                LnurlAuthFactory lnurlAuthFactory) {
            return http
                    .authorizeHttpRequests(it -> it.anyRequest().authenticated())
                    .with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> lnurlAuth
                            .loginPageEndpoint(it -> it.lnurlAuthFactory(lnurlAuthFactory)))
                    .build();
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private K1Manager k1Manager;

    private LnurlAuth assertWalletAndBrowserRejected() throws Exception {
        HttpTestClient client = new HttpTestClient(port);
        LnurlAuth lnurlAuth = parseLnurlAuth(client.get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).body());

        URI walletUri = TestWallets.random().authorize(lnurlAuth).toLnurl().toUri();
        HttpResponse<String> walletResponse = client.get(walletUri.getRawPath() + "?" + walletUri.getRawQuery());
        assertThat(walletResponse.statusCode(), is(401));
        assertThat(walletResponse.body(), containsString("ERROR"));

        assertThat(client.get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL).statusCode(), is(401));
        return lnurlAuth;
    }

    @Test
    void itShouldRejectIfPairingFails() throws Exception {
        THROW_ON_PAIRING.set(true);

        LnurlAuth lnurlAuth = assertWalletAndBrowserRejected();

        assertThat("k1 is released", k1Manager.isValid(lnurlAuth.getK1()), is(true));
        assertThat(PAIRED.containsKey(lnurlAuth.getK1()), is(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"locked", "disabled", "accountExpired", "credentialsExpired"})
    void itShouldRejectUserWithInactiveAccount(String status) throws Exception {
        THROW_ON_PAIRING.set(false);
        PAIRED_USER.set(User.withUsername(status).password("")
                .accountLocked(status.equals("locked"))
                .disabled(status.equals("disabled"))
                .accountExpired(status.equals("accountExpired"))
                .credentialsExpired(status.equals("credentialsExpired"))
                .build());

        LnurlAuth lnurlAuth = assertWalletAndBrowserRejected();

        assertThat("paired, but the browser is still rejected", PAIRED.containsKey(lnurlAuth.getK1()), is(true));
    }
}
