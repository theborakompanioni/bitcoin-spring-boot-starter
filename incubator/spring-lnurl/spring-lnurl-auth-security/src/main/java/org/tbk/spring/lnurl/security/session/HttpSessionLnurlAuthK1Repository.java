package org.tbk.spring.lnurl.security.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.util.Assert;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.simple.auth.SimpleK1;

import java.util.Optional;

/**
 * Stores the {@code k1} hex encoded in the http session.
 */
public final class HttpSessionLnurlAuthK1Repository implements LnurlAuthK1Repository {

    public static final String DEFAULT_ATTRIBUTE_NAME = "LNURL_AUTH_K1";

    private final String attributeName;

    public HttpSessionLnurlAuthK1Repository() {
        this(DEFAULT_ATTRIBUTE_NAME);
    }

    public HttpSessionLnurlAuthK1Repository(String attributeName) {
        Assert.hasText(attributeName, "'attributeName' must not be empty");
        this.attributeName = attributeName;
    }

    @Override
    public Optional<K1> load(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(attributeName) instanceof String k1Hex)) {
            return Optional.empty();
        }
        try {
            return Optional.of(SimpleK1.fromHex(k1Hex));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public void save(HttpServletRequest request, K1 k1) {
        request.getSession(true).setAttribute(attributeName, k1.toHex());
    }

    @Override
    public void remove(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(attributeName);
        }
    }
}
