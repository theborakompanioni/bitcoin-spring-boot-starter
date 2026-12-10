package org.tbk.spring.lnurl.security.session;

import jakarta.servlet.http.HttpServletRequest;
import org.tbk.lnurl.auth.K1;

import java.util.Optional;

/**
 * Stores the {@code k1} of the challenge shown to a browser.
 */
public interface LnurlAuthK1Repository {

    /**
     * Returns the stored {@code k1} - empty if none or an invalid value is stored.
     */
    Optional<K1> load(HttpServletRequest request);

    void save(HttpServletRequest request, K1 k1);

    void remove(HttpServletRequest request);
}
