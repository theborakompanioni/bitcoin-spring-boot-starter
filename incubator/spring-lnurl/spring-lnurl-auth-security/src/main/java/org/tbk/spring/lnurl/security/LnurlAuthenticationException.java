package org.tbk.spring.lnurl.security;

import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.core.AuthenticationException;

/**
 * Thrown if an authentication request has invalid parameters.
 * Not mapped by {@link DefaultAuthenticationEventPublisher}, so no failure event is published.
 */
public class LnurlAuthenticationException extends AuthenticationException {

    public LnurlAuthenticationException(String msg) {
        super(msg);
    }

    public LnurlAuthenticationException(String msg, Throwable cause) {
        super(msg, cause);
    }
}
