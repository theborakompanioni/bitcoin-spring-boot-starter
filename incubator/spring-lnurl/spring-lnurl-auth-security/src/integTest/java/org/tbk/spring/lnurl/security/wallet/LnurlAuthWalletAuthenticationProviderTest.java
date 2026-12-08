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
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.Signature;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.lnurl.auth.SimpleK1Manager;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.lnurl.simple.auth.SimpleSignature;
import org.tbk.lnurl.simple.auth.SimpleSignedLnurlAuth;
import org.tbk.lnurl.test.SimpleLnurlWallet;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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

    private Runnable pairingHook;

    private LnurlAuthUserPairingService pairingService;

    private LnurlAuthWalletAuthenticationProvider sut;

    @BeforeEach
    void setUp() {
        pairedUser = User.withUsername("user").password("").build();
        pairingError = null;
        pairingHook = () -> {
        };

        pairingService = new LnurlAuthUserPairingService() {
            @Override
            public UserDetails pairUserWithK1(SignedLnurlAuth auth) {
                pairingCount.incrementAndGet();
                pairingHook.run();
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

    /*
     * The following tests pin the behavior for signature encodings a wallet might send. Signature parsing and
     * verification is done by external libraries (secp256k1-kmp, bitcoin-kmp) - these tests make sure that
     * library updates do not silently change which signatures are accepted.
     */

    @Test
    void itShouldRejectHighSSignature() {
        // (r, s) and (r, n - s) are both valid ECDSA signatures, but only the "low-S" variant is accepted
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create());
        SignedLnurlAuth signed = wallet.authorize(lnurlAuth);

        BigInteger[] rs = decodeDer(signed.getSignature().toArray());
        BigInteger highS = CURVE_ORDER.subtract(rs[1]);
        assertThat("precondition: wallet signs with low-S", rs[1].compareTo(CURVE_ORDER.shiftRight(1)) <= 0, is(true));

        Signature highSSignature = SimpleSignature.fromHex(HexFormat.of().formatHex(encodeDer(rs[0], highS, false)));
        SignedLnurlAuth highSSigned = SimpleSignedLnurlAuth.create(lnurlAuth, signed.getLinkingKey(), highSSignature);

        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(highSSigned)));
        assertThat(pairingCount.get(), is(0));
    }

    @Test
    void itShouldRejectSignatureWithTrailingSighashByte() {
        // `SimpleSignature` accepts a trailing sighash byte, but the signature cannot be verified
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create());
        SignedLnurlAuth signed = wallet.authorize(lnurlAuth);

        byte[] der = signed.getSignature().toArray();
        byte[] withSighash = Arrays.copyOf(der, der.length + 1);
        withSighash[der.length] = 0x01; // SIGHASH_ALL

        Signature signature = SimpleSignature.fromHex(HexFormat.of().formatHex(withSighash));
        SignedLnurlAuth signedWithSighash = SimpleSignedLnurlAuth.create(lnurlAuth, signed.getLinkingKey(), signature);

        assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signedWithSighash)));
        assertThat(pairingCount.get(), is(0));
    }

    @Test
    void itShouldRejectNonMinimalDerEncoding() {
        LnurlAuth lnurlAuth = SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create());
        SignedLnurlAuth signed = wallet.authorize(lnurlAuth);

        BigInteger[] rs = decodeDer(signed.getSignature().toArray());
        String nonMinimal = HexFormat.of().formatHex(encodeDer(rs[0], rs[1], true));

        // strict DER (BIP66) requires minimal integer encodings
        assertThrows(IllegalArgumentException.class, () -> SimpleSignature.fromHex(nonMinimal));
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
    void itShouldOnlyAuthenticateOneOfConcurrentAttemptsWithSameK1() throws Exception {
        K1 k1 = k1Manager.create();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1));

        CountDownLatch pairingStarted = new CountDownLatch(1);
        CountDownLatch finishPairing = new CountDownLatch(1);
        pairingHook = () -> {
            pairingStarted.countDown();
            awaitUninterruptibly(finishPairing);
        };

        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Authentication> first = executor.submit(() -> sut.authenticate(new LnurlAuthWalletToken(signed)));
            assertThat("first attempt is pairing", pairingStarted.await(10, TimeUnit.SECONDS), is(true));

            // second attempt while the first one is still in progress
            assertThrows(BadCredentialsException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));

            finishPairing.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS).isAuthenticated(), is(true));
        } finally {
            finishPairing.countDown();
            executor.shutdownNow();
        }

        assertThat(pairingCount.get(), is(1));
        assertThat(k1Manager.isValid(k1), is(false));
    }

    @Test
    void itShouldRejectAttemptIfK1WasUsedAfterInitialValidation() {
        K1 k1 = k1Manager.create();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1));

        // simulates a concurrent attempt that completed (and invalidated the k1) after this attempt
        // validated the k1 initially, but before it reserved the k1 for itself
        AtomicInteger validations = new AtomicInteger();
        K1Manager usedInBetween = new K1Manager() {
            @Override
            public K1 create() {
                return k1Manager.create();
            }

            @Override
            public boolean isValid(K1 value) {
                return validations.incrementAndGet() == 1 && k1Manager.isValid(value);
            }

            @Override
            public void invalidate(K1 value) {
                k1Manager.invalidate(value);
            }
        };
        LnurlAuthWalletAuthenticationProvider provider = new LnurlAuthWalletAuthenticationProvider(usedInBetween, pairingService);

        assertThrows(BadCredentialsException.class, () -> provider.authenticate(new LnurlAuthWalletToken(signed)));
        assertThat(validations.get(), is(2));
        assertThat(pairingCount.get(), is(0));
    }

    @Test
    void itShouldAllowNewAttemptAfterFailedAttempt() {
        K1 k1 = k1Manager.create();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1));
        pairingError = new IllegalStateException("Simulated error");

        assertThrows(AuthenticationServiceException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));

        // the k1 must not stay blocked after a failed attempt
        pairingError = null;
        assertThat(sut.authenticate(new LnurlAuthWalletToken(signed)).isAuthenticated(), is(true));
        assertThat(pairingCount.get(), is(2));
    }

    @Test
    void itShouldRejectDisabledUser() {
        pairedUser = User.withUsername("user").password("").disabled(true).build();
        SignedLnurlAuth signed = wallet.authorize(SimpleLnurlAuth.create(LOGIN_URI, k1Manager.create()));

        assertThrows(DisabledException.class, () -> sut.authenticate(new LnurlAuthWalletToken(signed)));
    }

    private static void awaitUninterruptibly(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timeout while waiting for latch");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final BigInteger CURVE_ORDER =
            new BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16);

    private static BigInteger[] decodeDer(byte[] der) {
        int rLength = der[3];
        byte[] r = Arrays.copyOfRange(der, 4, 4 + rLength);
        int sLength = der[5 + rLength];
        byte[] s = Arrays.copyOfRange(der, 6 + rLength, 6 + rLength + sLength);
        return new BigInteger[]{new BigInteger(1, r), new BigInteger(1, s)};
    }

    private static byte[] encodeDer(BigInteger r, BigInteger s, boolean padR) {
        byte[] rBytes = r.toByteArray(); // minimal two's complement encoding (incl. leading zero if needed)
        if (padR) {
            byte[] padded = new byte[rBytes.length + 1];
            System.arraycopy(rBytes, 0, padded, 1, rBytes.length);
            rBytes = padded;
        }
        byte[] sBytes = s.toByteArray();

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        buffer.write(0x30);
        buffer.write(2 + rBytes.length + 2 + sBytes.length);
        buffer.write(0x02);
        buffer.write(rBytes.length);
        buffer.writeBytes(rBytes);
        buffer.write(0x02);
        buffer.write(sBytes.length);
        buffer.writeBytes(sBytes);
        return buffer.toByteArray();
    }
}
