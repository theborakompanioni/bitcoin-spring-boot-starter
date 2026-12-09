package org.tbk.lnurl;

import java.net.URI;

import static java.util.Objects.requireNonNull;

public interface Lnurl {

    static boolean isSupported(URI uri) {
        requireNonNull(uri, "'uri' must not be null");

        if (!"https".equals(uri.getScheme())) {
            // host can be null, e.g. for "http:/path" or registry-based authorities like "http://exa_mple.onion"
            String host = uri.getHost();
            boolean isLocal = "localhost".equals(host);
            boolean isTor = "http".equals(uri.getScheme()) && host != null && host.endsWith(".onion");
            return isLocal || isTor;
        }
        return true;
    }

    URI toUri();

    String toLnurlString();
}
