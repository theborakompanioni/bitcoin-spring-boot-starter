package org.tbk.spring.lnurl.security.userdetails;

import org.springframework.security.core.userdetails.UserDetails;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.auth.SignedLnurlAuth;

import java.util.Optional;

public interface LnurlAuthUserPairingService {

    /**
     * Pairs a user with {@link SignedLnurlAuth#getK1()} - called by the wallet endpoint with a verified request.
     * Usually finds or creates the user of {@link SignedLnurlAuth#getLinkingKey()}.
     *
     * @return the paired user
     */
    UserDetails pairUserWithK1(SignedLnurlAuth auth);

    /**
     * Finds the user paired by {@link #pairUserWithK1(SignedLnurlAuth)} - called often by the session and
     * session events endpoints.
     */
    Optional<UserDetails> findPairedUserByK1(K1 k1);
}
