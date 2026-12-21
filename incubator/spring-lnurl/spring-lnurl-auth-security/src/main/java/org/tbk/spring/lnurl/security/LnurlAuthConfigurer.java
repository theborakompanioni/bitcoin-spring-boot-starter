package org.tbk.spring.lnurl.security;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.SmartApplicationListener;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.servletapi.SecurityContextHolderAwareRequestFilter;
import org.springframework.util.Assert;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.spring.lnurl.security.session.HttpSessionLnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.session.LnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.session.LnurlAuthSessionAuthenticationFilter;
import org.tbk.spring.lnurl.security.session.LnurlAuthSessionAuthenticationProvider;
import org.tbk.spring.lnurl.security.session.LnurlAuthSessionAuthenticationSuccessHandler;
import org.tbk.spring.lnurl.security.session.LnurlAuthSessionEventsBroker;
import org.tbk.spring.lnurl.security.session.LnurlAuthSessionEventsFilter;
import org.tbk.spring.lnurl.security.ui.LnurlAuthLoginPageGeneratingFilter;
import org.tbk.spring.lnurl.security.ui.LoginPagePollingOptions;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;
import org.tbk.spring.lnurl.security.wallet.LnurlAuthWalletActionEvent;
import org.tbk.spring.lnurl.security.wallet.LnurlAuthWalletAuthenticationFilter;
import org.tbk.spring.lnurl.security.wallet.LnurlAuthWalletAuthenticationProvider;

import org.jspecify.annotations.Nullable;
import java.time.Duration;

import static java.util.Objects.requireNonNull;

/**
 * Adds lnurl-auth login to {@link HttpSecurity}. Create it with {@link #create}.
 *
 * <p>Endpoints are matched like the ones of form login - with the {@code PathPatternRequestMatcher.Builder}
 * of the application, e.g. including its base path.
 */
public final class LnurlAuthConfigurer extends AbstractHttpConfigurer<LnurlAuthConfigurer, HttpSecurity> {
    public static final String DEFAULT_LOGIN_PAGE_URL = "/lnurl-auth/login";
    public static final String DEFAULT_WALLET_LOGIN_URL = "/lnurl-auth/wallet/login";
    public static final String DEFAULT_SESSION_LOGIN_URL = "/lnurl-auth/session/migrate";
    public static final String DEFAULT_SESSION_EVENTS_URL = "/lnurl-auth/session/events";

    public static LnurlAuthConfigurer create(K1Manager k1Manager, LnurlAuthUserPairingService pairingService) {
        return new LnurlAuthConfigurer(k1Manager, pairingService);
    }

    private final K1Manager k1Manager;

    private final LnurlAuthUserPairingService pairingService;

    private LnurlAuthK1Repository k1Repository = new HttpSessionLnurlAuthK1Repository();

    private final WalletEndpointConfig walletEndpointConfig = new WalletEndpointConfig();
    private final SessionEndpointConfig sessionEndpointConfig = new SessionEndpointConfig();
    private final SessionEventsEndpointConfig sessionEventsEndpointConfig = new SessionEventsEndpointConfig();
    private final LoginPageEndpointConfig loginPageEndpointConfig = new LoginPageEndpointConfig();

    private LnurlAuthConfigurer(K1Manager k1Manager, LnurlAuthUserPairingService pairingService) {
        this.k1Manager = requireNonNull(k1Manager, "'k1Manager' must not be null");
        this.pairingService = requireNonNull(pairingService, "'pairingService' must not be null");
    }

    /**
     * Sets where the {@code k1} of the challenge shown to a browser is stored. Defaults to the http session.
     */
    public LnurlAuthConfigurer k1Repository(LnurlAuthK1Repository k1Repository) {
        this.k1Repository = requireNonNull(k1Repository, "'k1Repository' must not be null");
        return this;
    }

    public LnurlAuthConfigurer walletEndpoint(Customizer<WalletEndpointConfig> customizer) {
        customizer.customize(walletEndpointConfig);
        return this;
    }

    public LnurlAuthConfigurer sessionEndpoint(Customizer<SessionEndpointConfig> customizer) {
        customizer.customize(sessionEndpointConfig);
        return this;
    }

    public LnurlAuthConfigurer sessionEventsEndpoint(Customizer<SessionEventsEndpointConfig> customizer) {
        customizer.customize(sessionEventsEndpointConfig);
        return this;
    }

    public LnurlAuthConfigurer loginPageEndpoint(Customizer<LoginPageEndpointConfig> customizer) {
        customizer.customize(loginPageEndpointConfig);
        return this;
    }

    @Override
    public void configure(HttpSecurity http) {
        http
                .authenticationProvider(postProcess(new LnurlAuthWalletAuthenticationProvider(k1Manager, pairingService)))
                .addFilterAfter(postProcess(walletFilter(http)), SecurityContextHolderAwareRequestFilter.class)
                .authenticationProvider(postProcess(new LnurlAuthSessionAuthenticationProvider(pairingService)))
                .addFilterAfter(postProcess(sessionFilter(http)), SecurityContextHolderAwareRequestFilter.class);

        if (sessionEventsEndpointConfig.enabled) {
            http.addFilterAfter(postProcess(sessionEventsFilter(http)), SecurityContextHolderAwareRequestFilter.class);
        }

        if (loginPageEndpointConfig.lnurlAuthFactory != null) {
            http.addFilterAfter(postProcess(loginPageFilter()), SecurityContextHolderAwareRequestFilter.class);
        }
    }

    private LnurlAuthWalletAuthenticationFilter walletFilter(HttpSecurity http) {
        LnurlAuthWalletAuthenticationFilter filter = new LnurlAuthWalletAuthenticationFilter(
                getRequestMatcherBuilder().matcher(HttpMethod.GET, walletEndpointConfig.baseUri));
        filter.setAuthenticationManager(http.getSharedObject(AuthenticationManager.class));
        return filter;
    }

    private LnurlAuthSessionAuthenticationFilter sessionFilter(HttpSecurity http) {
        LnurlAuthSessionAuthenticationFilter filter = new LnurlAuthSessionAuthenticationFilter(
                getRequestMatcherBuilder().matcher(HttpMethod.GET, sessionEndpointConfig.baseUri), k1Repository);
        LnurlAuthSessionAuthenticationSuccessHandler successHandler = new LnurlAuthSessionAuthenticationSuccessHandler();
        RequestCache requestCache = http.getSharedObject(RequestCache.class);
        if (requestCache != null) {
            successHandler.setRequestCache(requestCache);
        }
        sessionEndpointConfig.successHandlerCustomizer.customize(successHandler);
        filter.setAuthenticationSuccessHandler(successHandler);
        filter.setAuthenticationManager(http.getSharedObject(AuthenticationManager.class));
        filter.setSessionAuthenticationStrategy(http.getSharedObject(SessionAuthenticationStrategy.class));
        SecurityContextRepository securityContextRepository = http.getSharedObject(SecurityContextRepository.class);
        if (securityContextRepository != null) {
            filter.setSecurityContextRepository(securityContextRepository);
        }
        return filter;
    }

    private LnurlAuthSessionEventsFilter sessionEventsFilter(HttpSecurity http) {
        LnurlAuthSessionEventsBroker broker = new LnurlAuthSessionEventsBroker(sessionEventsEndpointConfig.maxStreams);
        registerListener(http, broker);
        return new LnurlAuthSessionEventsFilter(
                getRequestMatcherBuilder().matcher(HttpMethod.GET, sessionEventsEndpointConfig.baseUri),
                k1Repository, pairingService, broker, sessionEventsEndpointConfig.timeout);
    }

    private LnurlAuthLoginPageGeneratingFilter loginPageFilter() {
        LnurlAuthLoginPageGeneratingFilter.Urls urls = new LnurlAuthLoginPageGeneratingFilter.Urls(
                loginPageEndpointConfig.baseUri,
                sessionEndpointConfig.baseUri,
                sessionEventsEndpointConfig.enabled ? sessionEventsEndpointConfig.baseUri : null);
        return new LnurlAuthLoginPageGeneratingFilter(
                getRequestMatcherBuilder().matcher(HttpMethod.GET, loginPageEndpointConfig.baseUri),
                loginPageEndpointConfig.lnurlAuthFactory, k1Repository, urls, loginPageEndpointConfig.pollingOptions);
    }

    /**
     * Notifies the broker of wallet logins and closes its streams on shutdown, before the web server stops.
     */
    private static void registerListener(HttpSecurity http, LnurlAuthSessionEventsBroker broker) {
        if (!(http.getSharedObject(ApplicationContext.class) instanceof ConfigurableApplicationContext context)) {
            throw new IllegalStateException("Session events need a ConfigurableApplicationContext");
        }
        context.addApplicationListener(new SmartApplicationListener() {
            @Override
            public boolean supportsEventType(Class<? extends ApplicationEvent> eventType) {
                return LnurlAuthWalletActionEvent.class.isAssignableFrom(eventType)
                       || ContextClosedEvent.class.isAssignableFrom(eventType);
            }

            // first: a failing listener stops the listeners after it
            @Override
            public int getOrder() {
                return Ordered.HIGHEST_PRECEDENCE;
            }

            @Override
            public void onApplicationEvent(ApplicationEvent event) {
                if (event instanceof LnurlAuthWalletActionEvent walletEvent) {
                    broker.notifyAuthenticated(walletEvent.getAuthentication().getAuth().getK1());
                } else if (event instanceof ContextClosedEvent closed && closed.getApplicationContext() == context) {
                    broker.closeAll();
                }
            }
        });
    }

    private static String path(String baseUri) {
        Assert.isTrue(baseUri != null && baseUri.startsWith("/") && baseUri.indexOf('?') < 0 && baseUri.indexOf('#') < 0,
                "'baseUri' must be a path without query or fragment");
        return baseUri;
    }

    public static final class WalletEndpointConfig {
        private String baseUri = DEFAULT_WALLET_LOGIN_URL;

        private WalletEndpointConfig() {
        }

        public WalletEndpointConfig baseUri(String baseUri) {
            this.baseUri = path(baseUri);
            return this;
        }
    }

    public static final class SessionEndpointConfig {
        private String baseUri = DEFAULT_SESSION_LOGIN_URL;

        private Customizer<LnurlAuthSessionAuthenticationSuccessHandler> successHandlerCustomizer = Customizer.withDefaults();

        private SessionEndpointConfig() {
        }

        public SessionEndpointConfig baseUri(String baseUri) {
            this.baseUri = path(baseUri);
            return this;
        }

        /**
         * Customizes the success handler, e.g. its default target url.
         */
        public SessionEndpointConfig successHandlerCustomizer(Customizer<LnurlAuthSessionAuthenticationSuccessHandler> successHandlerCustomizer) {
            this.successHandlerCustomizer = requireNonNull(successHandlerCustomizer, "'successHandlerCustomizer' must not be null");
            return this;
        }
    }

    public static final class SessionEventsEndpointConfig {
        private String baseUri = DEFAULT_SESSION_EVENTS_URL;

        private Duration timeout = Duration.ofSeconds(30);

        private int maxStreams = 1_000;

        private boolean enabled = true;

        private SessionEventsEndpointConfig() {
        }

        public SessionEventsEndpointConfig baseUri(String baseUri) {
            this.baseUri = path(baseUri);
            return this;
        }

        /**
         * Sets how long a stream stays open. Browsers reconnect after it closed. Defaults to 30 seconds.
         */
        public SessionEventsEndpointConfig timeout(Duration timeout) {
            Assert.isTrue(timeout != null && timeout.isPositive(), "'timeout' must be positive");
            this.timeout = timeout;
            return this;
        }

        /**
         * Sets the maximum number of open streams. Further clients get {@code 204 No Content}. Defaults to 1000.
         */
        public SessionEventsEndpointConfig maxStreams(int maxStreams) {
            Assert.isTrue(maxStreams > 0, "'maxStreams' must be positive");
            this.maxStreams = maxStreams;
            return this;
        }

        /**
         * Disables the event stream - the login page then only polls.
         */
        public SessionEventsEndpointConfig disable() {
            this.enabled = false;
            return this;
        }
    }

    public static final class LoginPageEndpointConfig {
        private String baseUri = DEFAULT_LOGIN_PAGE_URL;

        @Nullable
        private LnurlAuthFactory lnurlAuthFactory;

        private LoginPagePollingOptions pollingOptions = LoginPagePollingOptions.defaults();

        private LoginPageEndpointConfig() {
        }

        /**
         * Enables the default login page, which shows challenges created by the given factory.
         */
        public LoginPageEndpointConfig lnurlAuthFactory(LnurlAuthFactory lnurlAuthFactory) {
            this.lnurlAuthFactory = requireNonNull(lnurlAuthFactory, "'lnurlAuthFactory' must not be null");
            return this;
        }

        public LoginPageEndpointConfig baseUri(String baseUri) {
            this.baseUri = path(baseUri);
            return this;
        }

        public LoginPageEndpointConfig pollingOptions(LoginPagePollingOptions pollingOptions) {
            this.pollingOptions = requireNonNull(pollingOptions, "'pollingOptions' must not be null");
            return this;
        }
    }
}
