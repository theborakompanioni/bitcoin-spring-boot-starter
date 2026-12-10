package org.tbk.spring.lnurl.security.wallet;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.util.ForwardedHeaderUtils;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleSignedLnurlAuth;
import org.tbk.spring.lnurl.security.LnurlAuthenticationException;

import java.io.IOException;
import java.net.URI;

@Slf4j
public class LnurlAuthWalletAuthenticationFilter extends AbstractAuthenticationProcessingFilter {
    public LnurlAuthWalletAuthenticationFilter(RequestMatcher requestMatcher) {
        super(requestMatcher);

        // the handlers write the response expected by wallets - replace them to customize it
        this.setAuthenticationFailureHandler(new LnurlAuthWalletAuthenticationFailureHandler());
        this.setAuthenticationSuccessHandler(new LnurlAuthWalletAuthenticationSuccessHandler());
        this.setAllowSessionCreation(false);
    }

    @Override
    public final Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response) throws AuthenticationException {
        LnurlAuthWalletToken authRequest = buildToken(request);

        if (log.isDebugEnabled()) {
            SignedLnurlAuth auth = authRequest.getAuth();
            log.debug("got lnurl-auth wallet authentication request for k1 '{}' from '{}'", auth.getK1().toHex(), auth.getLinkingKey().toHex());
        }

        authRequest.setDetails(this.authenticationDetailsSource.buildDetails(request));

        return this.getAuthenticationManager().authenticate(authRequest);
    }

    @Override
    protected void successfulAuthentication(HttpServletRequest request, HttpServletResponse response, FilterChain chain, Authentication authResult) throws IOException, ServletException {
        if (authResult instanceof LnurlAuthWalletToken walletToken) {
            publishEvent(walletToken);
        }

        super.successfulAuthentication(request, response, chain, authResult);
    }

    private void publishEvent(LnurlAuthWalletToken walletToken) {
        if (this.eventPublisher != null) {
            this.eventPublisher.publishEvent(new LnurlAuthWalletActionEvent(this, walletToken));
        }
    }

    // the wallet is authenticated - a failing event listener must not change the response
    @Override
    public void setApplicationEventPublisher(ApplicationEventPublisher eventPublisher) {
        super.setApplicationEventPublisher(event -> {
            try {
                eventPublisher.publishEvent(event);
            } catch (RuntimeException e) {
                log.warn("Error in lnurl-auth wallet event listener: {}", e.getMessage(), e);
            }
        });
    }

    private static LnurlAuthWalletToken buildToken(HttpServletRequest request) {
        try {
            var sshr = new ServletServerHttpRequest(request);
            URI requestUri = ForwardedHeaderUtils.adaptFromForwardedHeaders(sshr.getURI(), sshr.getHeaders()).build().toUri();
            SignedLnurlAuth signedLnurlAuth = SimpleSignedLnurlAuth.from(requestUri);
            return new LnurlAuthWalletToken(signedLnurlAuth);
        } catch (IllegalArgumentException e) {
            throw new LnurlAuthenticationException(e.getMessage(), e);
        } catch (RuntimeException e) {
            throw new LnurlAuthenticationException("Cannot build wallet token from request", e);
        }
    }
}
