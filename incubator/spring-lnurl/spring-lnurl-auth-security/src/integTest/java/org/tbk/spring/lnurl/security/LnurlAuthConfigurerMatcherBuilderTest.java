package org.tbk.spring.lnurl.security;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.pattern.PathPatternParser;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.lnurl.auth.SimpleK1Manager;
import org.tbk.lnurl.auth.SimpleLnurlAuthFactory;
import org.tbk.spring.lnurl.security.test.shared.TestPairingService;
import org.tbk.spring.lnurl.security.test.shared.TestWallets;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;

/**
 * Endpoints are matched with the {@link PathPatternRequestMatcher.Builder} shared by {@link HttpSecurity} -
 * like logout and form login.
 */
class LnurlAuthConfigurerMatcherBuilderTest {
    private static final String BASE_PATH = "/base";

    abstract static class TestApplication {
        abstract PathPatternRequestMatcher.Builder requestMatcherBuilder();

        @Bean
        SimpleK1Manager k1Manager() {
            return new SimpleK1Manager();
        }

        @Bean
        LnurlAuthFactory lnurlAuthFactory(K1Manager k1Manager) {
            return new SimpleLnurlAuthFactory(URI.create("https://localhost" + BASE_PATH + LnurlAuthConfigurer.DEFAULT_WALLET_LOGIN_URL), k1Manager);
        }

        @Bean
        LnurlAuthUserPairingService pairingService() {
            return new TestPairingService(new InMemoryUserDetailsManager());
        }

        @Bean
        SecurityFilterChain securityFilterChain(HttpSecurity http, K1Manager k1Manager, LnurlAuthUserPairingService pairingService,
                                                LnurlAuthFactory lnurlAuthFactory) {
            http.setSharedObject(PathPatternRequestMatcher.Builder.class, requestMatcherBuilder());
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(it -> it.anyRequest().authenticated())
                    .logout(it -> it.logoutSuccessUrl("/"))
                    .with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> lnurlAuth
                            .loginPageEndpoint(it -> it.lnurlAuthFactory(lnurlAuthFactory)))
                    .build();
        }
    }

    @Nested
    @SpringBootTest(classes = BasePathTest.BasePathApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    class BasePathTest {

        @Configuration(proxyBeanMethods = false)
        @EnableAutoConfiguration
        @EnableWebSecurity
        static class BasePathApplication extends TestApplication {
            @Override
            PathPatternRequestMatcher.Builder requestMatcherBuilder() {
                return PathPatternRequestMatcher.withDefaults().basePath(BASE_PATH);
            }
        }

        @Autowired
        private MockMvc mockMvc;

        @Test
        void itShouldApplyBuilderToSpringEndpointsToo() throws Exception {
            // control: the builder is used by spring security itself
            mockMvc.perform(post(BASE_PATH + "/logout")).andExpect(status().isFound());
            mockMvc.perform(post("/logout")).andExpect(status().isForbidden());
        }

        @Test
        void itShouldServeWalletEndpointUnderBasePath() throws Exception {
            mockMvc.perform(get(BASE_PATH + LnurlAuthConfigurer.DEFAULT_WALLET_LOGIN_URL))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value("ERROR"));
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_WALLET_LOGIN_URL)).andExpect(status().isForbidden());
        }

        @Test
        void itShouldServeSessionEndpointUnderBasePath() throws Exception {
            mockMvc.perform(get(BASE_PATH + LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)).andExpect(status().isUnauthorized());
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL)).andExpect(status().isForbidden());
        }

        @Test
        void itShouldServeSessionEventsEndpointUnderBasePath() throws Exception {
            mockMvc.perform(get(BASE_PATH + LnurlAuthConfigurer.DEFAULT_SESSION_EVENTS_URL)).andExpect(status().isNoContent());
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_EVENTS_URL)).andExpect(status().isForbidden());
        }

        @Test
        void itShouldServeLoginPageUnderBasePathLinkingEndpointsUnderBasePath() throws Exception {
            mockMvc.perform(get(BASE_PATH + LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-login-url=\"" + BASE_PATH + LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL + "\"")))
                    .andExpect(content().string(containsString(BASE_PATH + LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL + "?script=default")))
                    .andExpect(content().string(containsString("data-session-migration-url=\"" + BASE_PATH + LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL + "\"")))
                    .andExpect(content().string(containsString("data-session-events-url=\"" + BASE_PATH + LnurlAuthConfigurer.DEFAULT_SESSION_EVENTS_URL + "\"")));
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL)).andExpect(status().isForbidden());
        }

        @Test
        void itShouldLogInWithTheLinksOfTheLoginPage() throws Exception {
            MockHttpSession session = new MockHttpSession();
            String html = mockMvc.perform(get(BASE_PATH + LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).session(session))
                    .andReturn().getResponse().getContentAsString();
            LnurlAuth lnurlAuth = parseLnurlAuth(html);

            URI walletUri = TestWallets.random().authorize(lnurlAuth).toLnurl().toUri();
            mockMvc.perform(get(walletUri)).andExpect(status().isOk());

            // follow the link rendered on the page - like its script does
            mockMvc.perform(get(dataAttribute(html, "data-session-migration-url")).session(session).accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("OK"));
            mockMvc.perform(get(BASE_PATH + LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL).session(session))
                    .andExpect(content().string(containsString("logged in")));
        }

        private static String dataAttribute(String html, String name) {
            Matcher matcher = Pattern.compile(name + "=\"([^\"]*)\"").matcher(html);
            assertThat(name + " present", matcher.find(), is(true));
            return matcher.group(1);
        }
    }

    @Nested
    @SpringBootTest(classes = ParserTest.ParserApplication.class)
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    class ParserTest {

        @Configuration(proxyBeanMethods = false)
        @EnableAutoConfiguration
        @EnableWebSecurity
        static class ParserApplication extends TestApplication {
            @Override
            PathPatternRequestMatcher.Builder requestMatcherBuilder() {
                PathPatternParser parser = new PathPatternParser();
                parser.setCaseSensitive(false);
                return PathPatternRequestMatcher.withPathPatternParser(parser);
            }
        }

        @Autowired
        private MockMvc mockMvc;

        @Test
        void itShouldMatchWithParserOfBuilder() throws Exception {
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL.toUpperCase(Locale.ROOT))).andExpect(status().isUnauthorized());
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_SESSION_EVENTS_URL.toUpperCase(Locale.ROOT))).andExpect(status().isNoContent());
            mockMvc.perform(get(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL.toUpperCase(Locale.ROOT)))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-session-migration-url=\"" + LnurlAuthConfigurer.DEFAULT_SESSION_LOGIN_URL + "\"")));
        }
    }
}
