package org.tbk.lightning.lnurl.example;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.security.autoconfigure.web.servlet.PathRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.builders.WebSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.firewall.StrictHttpFirewall;
import org.springframework.security.web.header.writers.XXssProtectionHeaderWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.session.HttpSessionLnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

@Slf4j
@EnableWebSecurity
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
class LnurlAuthExampleApplicationSecurityConfig implements WebSecurityCustomizer {
    static final String LNURL_AUTH_LOGIN_PAGE_PATH = "/login";
    static final String LNURL_AUTH_WALLET_LOGIN_PATH = "/api/v1/lnurl-auth/login/wallet";
    static final String LNURL_AUTH_SESSION_LOGIN_PATH = "/api/v1/lnurl-auth/login/session";
    static final String LNURL_AUTH_SESSION_K1_KEY = "my_lnurl_auth_k1";

    public static String lnurlAuthLoginPagePath() {
        return LNURL_AUTH_LOGIN_PAGE_PATH;
    }

    public static String lnurlAuthWalletLoginPath() {
        return LNURL_AUTH_WALLET_LOGIN_PATH;
    }

    public static String lnurlAuthSessionLoginPath() {
        return LNURL_AUTH_SESSION_LOGIN_PATH;
    }

    public static String lnurlAuthSessionK1Key() {
        return LNURL_AUTH_SESSION_K1_KEY;
    }

    @NonNull
    private final K1Manager lnurlAuthk1Manager;

    @NonNull
    private final LnurlAuthUserPairingService lnurlAuthUserPairingService;

    @NonNull
    private final LnurlAuthFactory lnurlAuthFactory;

    @Override
    public void customize(WebSecurity web) {
        web.httpFirewall(new StrictHttpFirewall());
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.NEVER)
                        .sessionFixation().migrateSession()
                )
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .logoutSuccessUrl("/")
                )
                .headers(headers -> headers
                        .xssProtection(xss -> xss.headerValue(XXssProtectionHeaderWriter.HeaderValue.ENABLED_MODE_BLOCK))
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; "
                                                                           + "script-src 'self'; "
                                                                           + "img-src 'self' data: https://robohash.org"))
                )
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(PathRequest.toStaticResources().atCommonLocations()).permitAll()
                        .requestMatchers(
                                PathPatternRequestMatcher.withDefaults().matcher("/"),
                                PathPatternRequestMatcher.withDefaults().matcher("/index.html")
                        ).permitAll()
                        .requestMatchers(
                                PathPatternRequestMatcher.withDefaults().matcher("/authenticated.html")
                        ).authenticated()
                        .requestMatchers(
                                PathPatternRequestMatcher.withDefaults().matcher("/api/v1/demo/**")
                        ).permitAll()
                        .anyRequest().authenticated()
                )
                /*
                 * An overly verbose definition of the lnurl-auth authorization filter configuration.
                 * This should demonstrate the ability of creating more customized setups.
                 */
                .with(LnurlAuthConfigurer.create(lnurlAuthk1Manager, lnurlAuthUserPairingService), it -> it
                        .k1Repository(new HttpSessionLnurlAuthK1Repository(lnurlAuthSessionK1Key()))
                        .loginPageEndpoint(login -> login
                                .lnurlAuthFactory(lnurlAuthFactory)
                                .baseUri(lnurlAuthLoginPagePath())
                        )
                        .sessionEndpoint(session -> session
                                .baseUri(lnurlAuthSessionLoginPath())
                                .successHandlerCustomizer(successHandler -> successHandler.setDefaultTargetUrl("/authenticated.html"))
                        )
                        .walletEndpoint(wallet -> wallet.baseUri(lnurlAuthWalletLoginPath()))
                );

        return http.build();
    }
}
