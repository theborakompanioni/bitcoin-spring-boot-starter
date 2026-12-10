package org.tbk.spring.lnurl.security.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.WebAttributes;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.SimpleK1Manager;
import org.tbk.lnurl.auth.SimpleLnurlAuthFactory;
import org.tbk.spring.lnurl.security.session.HttpSessionLnurlAuthK1Repository;

import java.net.URI;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.tbk.spring.lnurl.security.test.shared.LoginPageTestSupport.parseLnurlAuth;

/**
 * Unit test of the filter - without a security filter chain or application context.
 */
class LnurlAuthLoginPageGeneratingFilterTest {
    private static final String K1_KEY = "k1";

    private final HttpSessionLnurlAuthK1Repository k1Repository = new HttpSessionLnurlAuthK1Repository(K1_KEY);

    private final LnurlAuthLoginPageGeneratingFilter sut = filter(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/login"));

    private LnurlAuthLoginPageGeneratingFilter filter(RequestMatcher requestMatcher) {
        return new LnurlAuthLoginPageGeneratingFilter(
                requestMatcher,
                new SimpleLnurlAuthFactory(URI.create("https://example.com/wallet"), new SimpleK1Manager()),
                k1Repository,
                new LnurlAuthLoginPageGeneratingFilter.Urls("/login", "/session", "/events"),
                LoginPagePollingOptions.defaults()
        );
    }

    private record Result(MockHttpServletResponse response, MockFilterChain chain) {
        boolean passedOn() {
            return chain.getRequest() != null;
        }
    }

    private Result perform(MockHttpServletRequest request) throws Exception {
        return perform(sut, request);
    }

    private static Result perform(LnurlAuthLoginPageGeneratingFilter filter, MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Result(response, chain);
    }

    private static MockHttpServletRequest get(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        return request;
    }

    @Test
    void itShouldRenderLoginPageAndSaveK1InSession() throws Exception {
        MockHttpServletRequest request = get("/login");
        Result result = perform(request);

        assertThat(result.passedOn(), is(false));
        assertThat(result.response().getContentType(), is("text/html;charset=UTF-8"));

        LnurlAuth lnurlAuth = parseLnurlAuth(result.response().getContentAsString());
        assertThat(k1Repository.load(request).orElseThrow(), is(lnurlAuth.getK1()));
    }

    @Test
    void itShouldCreateNewChallengeOnEveryRequest() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest first = get("/login");
        first.setSession(session);
        MockHttpServletRequest second = get("/login");
        second.setSession(session);

        LnurlAuth firstLnurlAuth = parseLnurlAuth(perform(first).response().getContentAsString());
        LnurlAuth secondLnurlAuth = parseLnurlAuth(perform(second).response().getContentAsString());

        assertThat(secondLnurlAuth.getK1(), is(not(firstLnurlAuth.getK1())));
        assertThat(k1Repository.load(second).orElseThrow(), is(secondLnurlAuth.getK1()));
    }

    @Test
    void itShouldPrefixUrlsWithContextPath() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app/login");
        request.setContextPath("/app");
        request.setServletPath("/login");

        String html = perform(request).response().getContentAsString();

        assertThat(html, containsString("/app/login?script=default"));
        assertThat(html, containsString("/app/login?stylesheet=default"));
        assertThat(html, containsString("/app/session"));
        assertThat(html, containsString("/app/events"));
    }

    @Test
    void itShouldHandleOnlyRequestsOfGivenMatcher() throws Exception {
        LnurlAuthLoginPageGeneratingFilter filter = filter(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/other"));

        assertThat(perform(filter, get("/login")).passedOn(), is(true));
        assertThat(perform(filter, get("/other")).passedOn(), is(false));
        assertThat("only GET", perform(filter, new MockHttpServletRequest("POST", "/other")).passedOn(), is(true));
    }

    @Test
    void itShouldPrefixUrlsWithBasePathOfMatcher() throws Exception {
        LnurlAuthLoginPageGeneratingFilter filter = filter(PathPatternRequestMatcher.withDefaults().basePath("/base").matcher(HttpMethod.GET, "/login"));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app/base/login");
        request.setContextPath("/app");

        Result result = perform(filter, request);

        assertThat(result.passedOn(), is(false));
        String html = result.response().getContentAsString();
        assertThat(html, containsString("data-login-url=\"/app/base/login\""));
        assertThat(html, containsString("/app/base/login?script=default"));
        assertThat(html, containsString("/app/base/login?stylesheet=default"));
        assertThat(html, containsString("data-session-migration-url=\"/app/base/session\""));
        assertThat(html, containsString("data-session-events-url=\"/app/base/events\""));
    }

    @Test
    void itShouldIgnorePathParametersWhenPrefixingUrls() throws Exception {
        LnurlAuthLoginPageGeneratingFilter filter = filter(PathPatternRequestMatcher.withDefaults().basePath("/base").matcher(HttpMethod.GET, "/login"));

        String html = perform(filter, new MockHttpServletRequest("GET", "/base;a=1/login;b=2")).response().getContentAsString();

        assertThat(html, containsString("data-login-url=\"/base/login\""));
        assertThat(html, containsString("data-session-migration-url=\"/base/session\""));
    }

    @Test
    void itShouldNotPrefixUrlsIfPathDoesNotEndWithLoginPage() throws Exception {
        // e.g. a custom matcher handling another path
        LnurlAuthLoginPageGeneratingFilter filter = filter(request -> true);

        String html = perform(filter, new MockHttpServletRequest("GET", "/somewhere/else")).response().getContentAsString();

        assertThat(html, containsString("data-login-url=\"/login\""));
        assertThat(html, containsString("data-session-migration-url=\"/session\""));
    }

    @Test
    void itShouldServeScriptAndStylesheet() throws Exception {
        MockHttpServletRequest scriptRequest = get("/login");
        scriptRequest.setParameter("script", "default");
        MockHttpServletRequest stylesheetRequest = get("/login");
        stylesheetRequest.setParameter("stylesheet", "default");

        Result script = perform(scriptRequest);
        Result stylesheet = perform(stylesheetRequest);

        assertThat(script.response().getContentType(), is("text/javascript;charset=UTF-8"));
        assertThat(stylesheet.response().getContentType(), is("text/css;charset=UTF-8"));
        assertThat("no challenge created for static resources", scriptRequest.getSession(false), is(nullValue()));
        assertThat("no challenge created for static resources", stylesheetRequest.getSession(false), is(nullValue()));
    }

    @Test
    void itShouldNotCreateChallengeForAuthenticatedUser() throws Exception {
        MockHttpServletRequest request = get("/login");
        request.setUserPrincipal(UsernamePasswordAuthenticationToken.authenticated("alice", null, List.of()));

        Result result = perform(request);

        assertThat(result.response().getStatus(), is(200));
        assertThat(result.response().getContentAsString(), not(containsString("lightning:")));
        assertThat(request.getSession(false), is(nullValue()));
    }

    @Test
    void itShouldShowAuthenticationErrorOnlyOnceAndEscaped() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(WebAttributes.AUTHENTICATION_EXCEPTION, new BadCredentialsException("<script>alert(1)</script>"));
        MockHttpServletRequest request = get("/login");
        request.setSession(session);
        request.setParameter("error", "");

        String html = perform(request).response().getContentAsString();

        assertThat(html, containsString("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertThat(html, not(containsString("<script>alert(1)")));
        assertThat(session.getAttribute(WebAttributes.AUTHENTICATION_EXCEPTION), is(nullValue()));
    }

    @Test
    void itShouldShowGenericErrorWithoutSession() throws Exception {
        MockHttpServletRequest request = get("/login");
        request.setParameter("error", "");

        assertThat(perform(request).response().getContentAsString(), containsString("Login failed. Please try again."));
    }

    @Test
    void itShouldPassOnOtherRequests() throws Exception {
        assertThat(perform(get("/other")).passedOn(), is(true));
        MockHttpServletRequest post = get("/login");
        post.setMethod("POST");
        assertThat(perform(post).passedOn(), is(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/login?error", "/login#top"})
    void itShouldRejectLoginPageUrlWithQueryOrFragment(String loginPage) {
        assertThrows(IllegalArgumentException.class, () -> new LnurlAuthLoginPageGeneratingFilter.Urls(loginPage, "/session", null));
    }

    @Test
    void itShouldRejectEmptySessionEventsUrl() {
        assertThrows(IllegalArgumentException.class, () -> new LnurlAuthLoginPageGeneratingFilter.Urls("/login", "/session", ""));
    }
}
