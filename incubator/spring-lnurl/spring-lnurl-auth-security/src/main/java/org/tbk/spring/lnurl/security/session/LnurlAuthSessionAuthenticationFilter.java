package org.tbk.spring.lnurl.security.session;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.tbk.lnurl.auth.K1;

import java.io.IOException;

import static java.util.Objects.requireNonNull;

/**
 * Logs in the browser whose {@code k1} has been signed by a wallet - {@code 401 Unauthorized} until then.
 */
@Slf4j
public class LnurlAuthSessionAuthenticationFilter extends AbstractAuthenticationProcessingFilter {

    private final LnurlAuthK1Repository k1Repository;

    public LnurlAuthSessionAuthenticationFilter(RequestMatcher requestMatcher, LnurlAuthK1Repository k1Repository) {
        super(requireNonNull(requestMatcher, "'requestMatcher' must not be null"));
        this.k1Repository = requireNonNull(k1Repository, "'k1Repository' must not be null");

        this.setAuthenticationSuccessHandler(new LnurlAuthSessionAuthenticationSuccessHandler());

        // 401 without sendError: its error dispatch could be redirected to the login page, which replaces the k1
        AuthenticationEntryPointFailureHandler failureHandler =
                new AuthenticationEntryPointFailureHandler(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED));
        failureHandler.setRethrowAuthenticationServiceException(false);
        this.setAuthenticationFailureHandler(failureHandler);

        this.setAllowSessionCreation(false);
        this.setSecurityContextRepository(new HttpSessionSecurityContextRepository());
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response) throws AuthenticationException {
        // removed after login - further attempts fail with 401, but the user stays logged in
        K1 k1 = k1Repository.load(request)
                .orElseThrow(() -> new AuthenticationServiceException("'k1' is missing or invalid."));

        log.debug("got lnurl-auth session migration request for k1 '{}'", k1.toHex());

        LnurlAuthSessionToken token = new LnurlAuthSessionToken(k1);
        token.setDetails(this.authenticationDetailsSource.buildDetails(request));

        return this.getAuthenticationManager().authenticate(token);
    }

    @Override
    protected void successfulAuthentication(HttpServletRequest request, HttpServletResponse response, FilterChain chain,
                                            Authentication authResult) throws IOException, ServletException {
        // before the success handler commits the response - a repository might need to modify it
        k1Repository.remove(request);

        super.successfulAuthentication(request, response, chain, authResult);
    }
}
