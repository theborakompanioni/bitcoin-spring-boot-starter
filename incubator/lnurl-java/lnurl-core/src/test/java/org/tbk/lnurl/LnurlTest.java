package org.tbk.lnurl;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class LnurlTest {

    @Test
    void itShouldSupportHttpsLocalhostAndOnion() {
        assertThat(Lnurl.isSupported(URI.create("https://example.com/lnurl")), is(true));
        assertThat(Lnurl.isSupported(URI.create("http://localhost:8080/lnurl")), is(true));
        assertThat(Lnurl.isSupported(URI.create("http://example.onion/lnurl")), is(true));
    }

    @Test
    void itShouldNotSupportPlainHttp() {
        assertThat(Lnurl.isSupported(URI.create("http://example.com/lnurl")), is(false));
    }

    @Test
    void itShouldNotFailForUrisWithoutHost() {
        assertThat(Lnurl.isSupported(URI.create("http:/lnurl")), is(false));
        // underscore makes the authority registry-based - the host is null
        assertThat(Lnurl.isSupported(URI.create("http://exa_mple.onion/lnurl")), is(false));
    }
}
