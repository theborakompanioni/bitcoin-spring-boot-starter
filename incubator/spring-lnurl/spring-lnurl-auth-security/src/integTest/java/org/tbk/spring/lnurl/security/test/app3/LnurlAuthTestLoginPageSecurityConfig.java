package org.tbk.spring.lnurl.security.test.app3;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.tbk.spring.lnurl.security.ui.LoginPagePollingOptions;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.spring.lnurl.security.LnurlAuthConfigurer;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.time.Duration;

@EnableWebSecurity
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
class LnurlAuthTestLoginPageSecurityConfig {

    @NonNull
    private final LnurlAuthUserPairingService pairingService;

    @NonNull
    private final K1Manager k1Manager;

    @NonNull
    private final LnurlAuthFactory lnurlAuthFactory;

    /**
     * Redirect unauthenticated requests to the login page, as recommended in the readme.
     */
    @Value("${test.login-page-entry-point:false}")
    private boolean loginPageEntryPoint;

    @Value("${test.session-events.enabled:true}")
    private boolean sessionEventsEnabled;

    @Value("${test.session-events.timeout:PT10S}")
    private Duration sessionEventsTimeout;

    /**
     * Overrides the initial polling delay of the login page, e.g. to verify behaviour without polling.
     */
    @Value("${test.polling.initial-delay:}")
    private Duration pollingInitialDelay;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        if (loginPageEntryPoint) {
            http.exceptionHandling(it -> it.authenticationEntryPoint(
                    new LoginUrlAuthenticationEntryPoint(LnurlAuthConfigurer.DEFAULT_LOGIN_PAGE_URL)));
        }

        http
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.NEVER)
                        .sessionFixation().migrateSession()
                )
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                .with(LnurlAuthConfigurer.create(k1Manager, pairingService), it -> it
                        .loginPageEndpoint(loginPage -> loginPage
                                .lnurlAuthFactory(lnurlAuthFactory)
                                .pollingOptions(pollingOptions()))
                        .sessionEventsEndpoint(events -> {
                            events.timeout(sessionEventsTimeout);
                            if (!sessionEventsEnabled) {
                                events.disable();
                            }
                        })
                        .sessionEndpoint(session -> session
                                .successHandlerCustomizer(successHandler -> successHandler.setDefaultTargetUrl(LnurlAuthTestApplicationWithLoginPage.TARGET_URL))
                        )
                );

        return http.build();
    }

    private LoginPagePollingOptions pollingOptions() {
        LoginPagePollingOptions defaults = LnurlAuthTestApplicationWithLoginPage.POLLING_OPTIONS;
        if (pollingInitialDelay == null) {
            return defaults;
        }
        return new LoginPagePollingOptions(pollingInitialDelay, defaults.interval(), defaults.maxAttempts());
    }
}
