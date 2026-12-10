package org.tbk.spring.lnurl.security.session;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.tbk.spring.lnurl.security.LnurlAuthenticationException;
import org.tbk.spring.lnurl.security.test.shared.TestPairingService;


import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.tbk.spring.lnurl.security.test.shared.TestWallets.randomK1;

class LnurlAuthSessionAuthenticationProviderTest {

    private final LnurlAuthSessionAuthenticationProvider sut =
            new LnurlAuthSessionAuthenticationProvider(new TestPairingService(new InMemoryUserDetailsManager()));

    @Test
    void itShouldRejectAlreadyAuthenticatedToken() {
        UserDetails user = User.withUsername("user").password("").build();
        Authentication authenticated = new LnurlAuthSessionToken(randomK1(), user, AuthorityUtils.NO_AUTHORITIES);

        LnurlAuthenticationException e = assertThrows(LnurlAuthenticationException.class, () -> sut.authenticate(authenticated));
        assertThat(e.getMessage(), is("Already authenticated."));
    }

    @Test
    void itShouldRejectK1WithoutPairedUser() {
        LnurlAuthenticationException e = assertThrows(LnurlAuthenticationException.class,
                () -> sut.authenticate(new LnurlAuthSessionToken(randomK1())));
        assertThat(e.getMessage(), is("Cannot migrate session."));
    }
}
