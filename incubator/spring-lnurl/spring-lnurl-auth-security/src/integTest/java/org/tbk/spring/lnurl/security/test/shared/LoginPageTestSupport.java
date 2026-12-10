package org.tbk.spring.lnurl.security.test.shared;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.simple.SimpleLnurl;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

public final class LoginPageTestSupport {
    private static final Pattern LNURL_PATTERN = Pattern.compile("lightning:(lnurl1[02-9ac-hj-np-z]+)");

    private LoginPageTestSupport() {
        throw new UnsupportedOperationException();
    }

    /**
     * Parses the lnurl-auth challenge displayed on the default login page.
     *
     * @param html the login page
     * @return the challenge
     */
    public static LnurlAuth parseLnurlAuth(String html) {
        Matcher matcher = LNURL_PATTERN.matcher(html);
        assertThat("lnurl found in page", matcher.find(), is(true));
        return SimpleLnurlAuth.parse(SimpleLnurl.fromBech32(matcher.group(1)));
    }

    /**
     * Creates a session of a logged-in user (spring-security-test is not available).
     *
     * @param username the name of the user
     * @return the session
     */
    public static MockHttpSession authenticatedSession(String username) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(UsernamePasswordAuthenticationToken.authenticated(username, null, List.of())));
        return session;
    }
}
