package org.tbk.spring.lnurl.security.wallet;

import org.springframework.context.ApplicationEvent;

import static java.util.Objects.requireNonNull;

/**
 * Published after a wallet has been authenticated.
 */
public final class LnurlAuthWalletActionEvent extends ApplicationEvent {

    private final LnurlAuthWalletToken authentication;

    LnurlAuthWalletActionEvent(Object source, LnurlAuthWalletToken authentication) {
        super(source);
        this.authentication = requireNonNull(authentication);
    }

    public LnurlAuthWalletToken getAuthentication() {
        return authentication;
    }
}
