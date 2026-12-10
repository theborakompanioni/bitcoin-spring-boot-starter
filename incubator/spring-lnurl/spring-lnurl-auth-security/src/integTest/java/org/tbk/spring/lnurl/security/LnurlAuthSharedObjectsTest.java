package org.tbk.spring.lnurl.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.spring.lnurl.security.session.HttpSessionLnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.test.shared.LnurlAuthTestConfig;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The session endpoint uses the security context repository and request cache of the application.
 */
@SpringBootTest(classes = LnurlAuthSharedObjectsTest.TestApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LnurlAuthSharedObjectsTest {

    static class CountingSecurityContextRepository extends HttpSessionSecurityContextRepository {
        final AtomicInteger saved = new AtomicInteger();

        @Override
        public void saveContext(SecurityContext context, HttpServletRequest request, HttpServletResponse response) {
            saved.incrementAndGet();
            super.saveContext(context, request, response);
        }
    }

    static class CountingRequestCache extends HttpSessionRequestCache {
        final AtomicInteger read = new AtomicInteger();

        @Override
        public SavedRequest getRequest(HttpServletRequest request, HttpServletResponse response) {
            read.incrementAndGet();
            return super.getRequest(request, response);
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableWebSecurity
    @Import(LnurlAuthTestConfig.class)
    static class TestApplication {
        @Bean
        CountingSecurityContextRepository securityContextRepository() {
            return new CountingSecurityContextRepository();
        }

        @Bean
        CountingRequestCache requestCache() {
            return new CountingRequestCache();
        }

        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, K1Manager k1Manager, LnurlAuthUserPairingService pairingService,
                                                CountingSecurityContextRepository securityContextRepository,
                                                CountingRequestCache requestCache) {
            return http
                    .securityContext(it -> it.securityContextRepository(securityContextRepository))
                    .requestCache(it -> it.requestCache(requestCache))
                    .with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> {
                    })
                    .build();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private K1Manager k1Manager;

    @Autowired
    private LnurlAuthUserPairingService pairingService;

    @Autowired
    private CountingSecurityContextRepository securityContextRepository;

    @Autowired
    private CountingRequestCache requestCache;

    @Test
    void itShouldUseConfiguredRepositoryAndRequestCache() throws Exception {
        SignedLnurlAuth signed = TestWallets.random().authorize(SimpleLnurlAuth.create(URI.create("https://localhost"), k1Manager.create()));
        pairingService.pairUserWithK1(signed);

        mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)
                        .sessionAttr(HttpSessionLnurlAuthK1Repository.DEFAULT_ATTRIBUTE_NAME, signed.getK1().toHex()))
                .andExpect(status().isFound());

        assertThat(securityContextRepository.saved.get(), is(1));
        assertThat(requestCache.read.get(), greaterThan(0));
    }
}
