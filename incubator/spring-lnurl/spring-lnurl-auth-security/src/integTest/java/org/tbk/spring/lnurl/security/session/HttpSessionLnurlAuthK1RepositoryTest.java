package org.tbk.spring.lnurl.security.session;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.tbk.lnurl.auth.K1;

import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.tbk.spring.lnurl.security.test.shared.TestWallets.randomK1;

class HttpSessionLnurlAuthK1RepositoryTest {
    private static final String KEY = "k1";

    private final HttpSessionLnurlAuthK1Repository sut = new HttpSessionLnurlAuthK1Repository(KEY);

    private static MockHttpServletRequest requestWithSessionValue(Object value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(KEY, value);
        request.setSession(session);
        return request;
    }

    @Test
    void itShouldRejectEmptyAttributeName() {
        assertThrows(IllegalArgumentException.class, () -> new HttpSessionLnurlAuthK1Repository(""));
    }

    @Test
    void itShouldSaveLoadAndRemoveK1() {
        K1 k1 = randomK1();
        MockHttpServletRequest request = new MockHttpServletRequest();

        sut.save(request, k1);
        assertThat(request.getSession(false).getAttribute(KEY), is(k1.toHex()));
        assertThat(sut.load(request), is(Optional.of(k1)));

        sut.remove(request);
        assertThat(sut.load(request), is(Optional.empty()));
        assertThat("session is kept", request.getSession(false), is(notNullValue()));
    }

    @Test
    void itShouldReplaceK1() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        K1 k1 = randomK1();

        sut.save(request, randomK1());
        sut.save(request, k1);

        assertThat(sut.load(request), is(Optional.of(k1)));
    }

    @Test
    void itShouldNotCreateSessionOnLoadOrRemove() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThat(sut.load(request), is(Optional.empty()));
        sut.remove(request);

        assertThat(request.getSession(false), is(nullValue()));
    }

    @Test
    void itShouldIgnoreInvalidValues() {
        assertThat(sut.load(requestWithSessionValue("not-hex")), is(Optional.empty()));
        assertThat(sut.load(requestWithSessionValue("00")), is(Optional.empty()));
        assertThat(sut.load(requestWithSessionValue(42)), is(Optional.empty()));
    }
}
