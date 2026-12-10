package org.tbk.spring.lnurl.security.test.shared;

import org.tbk.lnurl.simple.auth.SimpleK1;
import org.tbk.lnurl.simple.auth.SimpleLnurlAuth;
import org.tbk.lnurl.test.SimpleLnurlWallet;

import java.net.URI;
import java.security.SecureRandom;

public final class TestWallets {
    private static final SecureRandom RANDOM = new SecureRandom();

    static {
        // the first use of secp256k1 can take a while - do it upfront, so tests depending on timing are not affected
        random().authorize(SimpleLnurlAuth.create(URI.create("https://localhost/warmup"), randomK1()));
    }

    private TestWallets() {
        throw new UnsupportedOperationException();
    }

    /**
     * Returns a wallet with a random seed - i.e. a new user.
     *
     * @return a new wallet
     */
    public static SimpleLnurlWallet random() {
        byte[] seed = new byte[32];
        RANDOM.nextBytes(seed);
        return SimpleLnurlWallet.fromSeed(seed);
    }

    public static SimpleK1 randomK1() {
        byte[] k1 = new byte[32];
        RANDOM.nextBytes(k1);
        return SimpleK1.fromBytes(k1);
    }
}
