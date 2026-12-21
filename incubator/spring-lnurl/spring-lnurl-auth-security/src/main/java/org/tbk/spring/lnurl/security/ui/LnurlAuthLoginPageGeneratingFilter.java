package org.tbk.spring.lnurl.security.ui;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.WebAttributes;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.GenericFilterBean;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.LnurlAuthFactory;
import org.tbk.spring.lnurl.security.session.LnurlAuthK1Repository;
import org.tbk.spring.lnurl.security.ui.LoginPageRenderer.LoginForm;
import org.tbk.spring.lnurl.security.ui.LoginPageRenderer.Message;

import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static java.util.Objects.requireNonNull;

/**
 * Serves the default login page on requests matching the given matcher - usually {@code GET} {@link Urls#loginPage()}.
 *
 * <p>{@code ?script=default} and {@code ?stylesheet=default} serve its script and stylesheet.
 * Links get the prefix the matcher adds to {@link Urls#loginPage()}, e.g. the base path of a
 * {@code PathPatternRequestMatcher.Builder}.
 */
public class LnurlAuthLoginPageGeneratingFilter extends GenericFilterBean {

    private static final String HTML_CONTENT_TYPE = new MediaType("text", "html", StandardCharsets.UTF_8).toString();
    private static final String STYLESHEET_CONTENT_TYPE = new MediaType("text", "css", StandardCharsets.UTF_8).toString();
    private static final String JAVASCRIPT_CONTENT_TYPE = new MediaType("text", "javascript", StandardCharsets.UTF_8).toString();

    private static final String LOGIN_ERROR_MESSAGE = "Login failed. Please try again.";
    private static final String LOGOUT_MESSAGE = "You have been logged out.";

    /**
     * The paths of the login page and the endpoints it calls - without context path.
     * {@code sessionEvents} is {@code null} if the page should only poll.
     */
    public record Urls(String loginPage, String sessionMigration, @Nullable String sessionEvents) {
        public Urls {
            Assert.hasText(loginPage, "'loginPage' must not be empty");
            Assert.isTrue(loginPage.indexOf('?') < 0 && loginPage.indexOf('#') < 0, "'loginPage' must not contain a query or fragment");
            Assert.hasText(sessionMigration, "'sessionMigration' must not be empty");
            Assert.isTrue(sessionEvents == null || StringUtils.hasText(sessionEvents), "'sessionEvents' must be null or not empty");
        }
    }

    private final LnurlAuthFactory lnurlAuthFactory;

    private final LnurlAuthK1Repository k1Repository;

    private final Urls urls;

    private final LoginPagePollingOptions pollingOptions;

    private final RequestMatcher requestMatcher;

    private final LoginPageRenderer renderer = new LoginPageRenderer();

    public LnurlAuthLoginPageGeneratingFilter(RequestMatcher requestMatcher,
                                              LnurlAuthFactory lnurlAuthFactory,
                                              LnurlAuthK1Repository k1Repository,
                                              Urls urls,
                                              LoginPagePollingOptions pollingOptions) {
        this.requestMatcher = requireNonNull(requestMatcher);
        this.lnurlAuthFactory = requireNonNull(lnurlAuthFactory);
        this.k1Repository = requireNonNull(k1Repository);
        this.urls = requireNonNull(urls);
        this.pollingOptions = requireNonNull(pollingOptions);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
        if (request instanceof HttpServletRequest httpRequest
            && response instanceof HttpServletResponse httpResponse
            && requestMatcher.matches(httpRequest)) {
            handle(httpRequest, httpResponse);
        } else {
            chain.doFilter(request, response);
        }
    }

    private void handle(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (hasParameter(request, "script")) {
            write(response, JAVASCRIPT_CONTENT_TYPE, renderer.script());
        } else if (hasParameter(request, "stylesheet")) {
            write(response, STYLESHEET_CONTENT_TYPE, renderer.stylesheet());
        } else {
            write(response, HTML_CONTENT_TYPE, renderLoginPage(request));
        }
    }

    private String renderLoginPage(HttpServletRequest request) {
        String root = request.getContextPath() + pathPrefix(request);
        String baseUrl = root + urls.loginPage();
        String stylesheetUrl = baseUrl + "?stylesheet=default";

        // logged-in users must not start a new login: if another wallet signed the new challenge,
        // the session would switch to that user
        boolean authenticated = request.getUserPrincipal() != null;
        if (authenticated) {
            return renderer.renderAuthenticated(stylesheetUrl);
        }

        Message message = message(request);

        LnurlAuth lnurlAuth = lnurlAuthFactory.createLnUrlAuth();
        k1Repository.save(request, lnurlAuth.getK1());

        return renderer.renderLoginForm(new LoginForm(
                baseUrl,
                stylesheetUrl,
                baseUrl + "?script=default",
                root + urls.sessionMigration(),
                urls.sessionEvents() == null ? null : root + urls.sessionEvents(),
                lnurlAuth.toLnurl(),
                pollingOptions,
                message
        ));
    }

    /**
     * Returns the part of the request path between context path and {@link Urls#loginPage()} - empty if the path
     * does not end with it.
     */
    private String pathPrefix(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length()).replaceAll(";[^/]*", "");
        String loginPage = urls.loginPage();
        int prefixLength = path.length() - loginPage.length();
        boolean prefixed = prefixLength > 0 && path.regionMatches(true, prefixLength, loginPage, 0, loginPage.length());
        return prefixed ? path.substring(0, prefixLength) : "";
    }

    @Nullable
    private static Message message(HttpServletRequest request) {
        if (hasParameter(request, "error")) {
            return new Message(Message.Type.ERROR, popAuthenticationErrorMessage(request));
        }
        if (hasParameter(request, "logout")) {
            return new Message(Message.Type.INFO, LOGOUT_MESSAGE);
        }
        return null;
    }

    // removed, so it is only shown once
    private static String popAuthenticationErrorMessage(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return LOGIN_ERROR_MESSAGE;
        }
        Object exception = session.getAttribute(WebAttributes.AUTHENTICATION_EXCEPTION);
        session.removeAttribute(WebAttributes.AUTHENTICATION_EXCEPTION);

        if (exception instanceof AuthenticationException e && StringUtils.hasText(e.getMessage())) {
            return e.getMessage();
        }
        return LOGIN_ERROR_MESSAGE;
    }

    @SuppressFBWarnings(value = "SERVLET_PARAMETER", justification = "only the presence of the parameter is checked")
    private static boolean hasParameter(HttpServletRequest request, String name) {
        return request.getParameter(name) != null;
    }

    private static void write(HttpServletResponse response, String contentType, String content) throws IOException {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        response.setContentType(contentType);
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
    }
}
