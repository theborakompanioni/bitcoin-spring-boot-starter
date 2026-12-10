package org.tbk.spring.lnurl.security.session;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.security.web.DefaultRedirectStrategy;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

@Slf4j
final class LnurlAuthSessionRedirectStrategy extends DefaultRedirectStrategy {

    @Override
    @SuppressFBWarnings(value = "XSS_SERVLET", justification = "false positive")
    public void sendRedirect(HttpServletRequest request, HttpServletResponse response, String requestedUrl) throws IOException {
        String url = requestedUrl;
        if (!isSameOrigin(request, url)) {
            // e.g. a target url parameter pointing to another site - must not turn the login into an open redirect
            log.warn("Refusing to redirect to another origin after lnurl-auth session login - redirecting to '/' instead");
            url = "/";
        }

        if (!clientPrefersJson(request)) {
            super.sendRedirect(request, response, url);
        } else {
            String targetUrl = calculateRedirectUrl(request.getContextPath(), url);
            String body = """
                    {
                      "status": "OK",
                      "headers": {
                        "location": "%s"
                      }
                    }""".formatted(escapeJsonString(targetUrl));

            // prevent redirection and write a json to the client indicating successful authentication
            response.setStatus(HttpStatus.OK.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(body);
        }
    }

    /**
     * Returns true if the url is a path, or an absolute url with the scheme, host and port of the request.
     */
    @SuppressFBWarnings(value = {"SERVLET_SERVER_NAME", "IMPROPER_UNICODE"}, justification = "a client sending another "
            + "host can only redirect itself - links cannot set the host header of a victim; schemes and hosts are ascii")
    static boolean isSameOrigin(HttpServletRequest request, String url) {
        String beforeQuery = url.split("[?#]", 2)[0];
        if (beforeQuery.startsWith("//") || beforeQuery.indexOf('\\') >= 0) {
            // browsers treat e.g. "//host" and "/\\host" like absolute urls without scheme
            return false;
        }
        if (beforeQuery.startsWith("/")) {
            // a path - its query might not be a valid uri, but cannot change the origin
            return true;
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        if (uri.getScheme() == null && uri.getRawAuthority() == null) {
            return true;
        }
        return request.getScheme().equalsIgnoreCase(uri.getScheme())
               && request.getServerName().equalsIgnoreCase(uri.getHost())
               && request.getServerPort() == port(uri);
    }

    @SuppressFBWarnings(value = "IMPROPER_UNICODE", justification = "schemes are ascii")
    private static int port(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    /**
     * Returns true if json is the most preferred media type of the {@code Accept} header - by quality, then order.
     * Parameters like {@code charset} are ignored.
     */
    private static boolean clientPrefersJson(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        if (accept == null) {
            return false;
        }
        try {
            MediaType preferred = null;
            for (MediaType mediaType : MediaType.parseMediaTypes(accept)) {
                // on equal quality, the first one wins
                if (mediaType.getQualityValue() > 0
                    && (preferred == null || mediaType.getQualityValue() > preferred.getQualityValue())) {
                    preferred = mediaType;
                }
            }
            return preferred != null && MediaType.APPLICATION_JSON.equalsTypeAndSubtype(preferred);
        } catch (InvalidMediaTypeException e) {
            return false;
        }
    }

    /**
     * Escapes a value to be safely embedded in a JSON string literal - the url can contain user input,
     * e.g. the query string of a saved request, which must not be able to alter the structure of the response.
     */
    static String escapeJsonString(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                default -> {
                    if (c < 0x20) {
                        sb.append("\\u%04x".formatted((int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
