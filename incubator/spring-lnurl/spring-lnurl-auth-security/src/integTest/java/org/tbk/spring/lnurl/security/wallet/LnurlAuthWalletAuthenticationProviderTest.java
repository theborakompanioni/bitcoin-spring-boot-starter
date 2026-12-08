package org.tbk.spring.lnurl.security.wallet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.auth.Signature;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.auth.SimpleK1Manager;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleSignature;
import org.tbk.lnurl.simple.auth.SimpleSignedLnurlAuth;
import org.tbk.lnurl.test.SimpleLnurlWallet;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies the security relevant checks of the wallet authentication: k1 validity, signature verification
 * and replay protection (a k1 can only be used once).
 */
class LnurlAuthWalletAuthenticationProviderTest {

    private static final URI LOGIN_URI = URI.create("https://www.example.com/lnurl-auth/wallet/login");

    private final SimpleLnurlWallet wallet = SimpleLnurlWallet.fromSeed("wallet".getBytes(StandardCharsets.UTF_8));
    private final SimpleLnurlWallet otherWallet = SimpleLnurlWallet.fromSeed("other wallet".getBytes(StandardCharsets.UTF_8));

    private final SimpleK1Manager k1Manager = new SimpleK1Manager();

    private final AtomicInteger pairingCount = new AtomicInteger();

    private UserDetails pairedUser;

    private RuntimeException pairingError;

    private LnurlAuthWalletAuthenticationProvider sut;

    @BeforeEach
    void setUp() {
        pairedUser = User.withUsername("user").password("").build();
        pairingError = null;

        LnurlAuthUserPairingService pairingService = new LnurlAuthUserPairingService() {
            @Override
            public UserDetails pairUserWithK1(SignedLnurlAuth auth) {
                pairingCount.incrementAndGet();
                if (pairingError != null) {
                    throw pairingError;
                }
                return pairedUser;
            }

            @Override
            public Optional<UserDetails> findPairedUserByK1(K1 k1) {
                throw new UnsupportedOperationException();
            }
        };
        sut = new LnurlAuthWalletAuthenticationProvider(k1Manager, pairingService);
    }

    @Test
    void itShouldAuthenticateValidSignature() {
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create());

        Authentication result = sut.authenticate(new LnurlAuthWalletToken(wallet.authorize(lnurlAuth)));

        assertThat(result.isAuthenticated(), is(true));
        assertThat(result.getPrincipal(), is(pairedUser));
        assertThat(pairingCount.get(), is(1));
    }

    @Test
    void itShouldInvalidateK1AfterSuccessfulAuthentication() {
        K1 k1 = k1Manager.create();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1));

        sut.authenticate(new LnurlAuthWalletToken(signed));
        assertThat(k1Manager.isValid(k1), is(false));

        // replaying the very same signed request must fail
        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));
        assertThat(pairingCount.get(), is(1));
    }

    @Test
    void itShouldRejectUnknownK1() {
        K1 unknownK1 = new org.tbk.lnurl.auth.SimpleK1Factory().create();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, unknownK1));

        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));
        assertThat(pairingCount.get(), is(0));
    }

    @Test
    void itShouldRejectSignatureOfOtherK1() {
        K1 k1 = k1Manager.create();
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1);
        SignedLnurlAuth signedOtherK1 = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create()));

        // valid k1, but the signature is over a different k1
        SignedLnurlAuth forged = SimpleSignedLnurlAuth.create(lnurlAuth, signedOtherK1.getLinkingKey(), signedOtherK1.getSignature());

        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(forged)));
        assertThat(pairingCount.get(), is(0));
        assertThat("k1 must stay valid after a failed attempt", k1Manager.isValid(k1), is(true));
    }

    @Test
    void itShouldRejectSignatureOfOtherLinkingKey() {
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create());
        SignedLnurlAuth signedByOtherWallet = otherWallet.authorize(lnurlAuth);

        // claim to be `wallet` but present a signature of `otherWallet`
        SignedLnurlAuth forged = SimpleSignedLnurlAuth.create(lnurlAuth,
                wallet.deriveLinkingPublicKey(LOGIN_URI), signedByOtherWallet.getSignature());

        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(forged)));
        assertThat(pairingCount.get(), is(0));
    }

    @Test
    void itShouldRejectSignatureWithOutOfRangeValues() {
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create());

        // structurally valid DER signature, but r and s are larger than the curve order
        String outOfRange = "00" + "ff".repeat(32);
        Signature invalidSignature = SimpleSignature.fromHex("3046" + "0221" + outOfRange + "0221" + outOfRange);
        SignedLnurlAuth forged = SimpleSignedLnurlAuth.create(lnurlAuth, wallet.deriveLinkingPublicKey(LOGIN_URI), invalidSignature);

        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(forged)));
        assertThat(pairingCount.get(), is(0));
    }

    @Test
    void itShouldNotInvalidateK1IfPairingFails() {
        K1 k1 = k1Manager.create();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1));
        pairingError = new IllegalStateException("Simulated error");

        assertThrows(AuthenticationServiceException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));
        assertThat(k1Manager.isValid(k1), is(true));
    }

    @Test
    void itShouldRejectDisabledUser() {
        pairedUser = User.withUsername("user").password("").disabled(true).build();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create()));

        assertThrows(DisabledException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));
    }
}
