package org.tbk.lnurl.auth;

import org.junit.jupiter.api.Test;
import org.tbk.lnurl.auth.LnurlAuth.Action;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LnurlAuthActionTest {

    @Test
    void itShouldParseActions() {
        assertThat(Action.parse("register"), is(Action.REGISTER));
        assertThat(Action.parse("login"), is(Action.LOGIN));
        assertThat(Action.parse("link"), is(Action.LINK));
        assertThat(Action.parse("auth"), is(Action.AUTH));
    }

    @Test
    void itShouldParseActionsCaseInsensitive() {
        assertThat(Action.parse("LOGIN"), is(Action.LOGIN));
        assertThat(Action.parse("Register"), is(Action.REGISTER));
        assertThat(Action.parse("liNK"), is(Action.LINK));
    }

    @Test
    void itShouldRejectUnknownActions() {
        assertThrows(IllegalArgumentException.class, () -> Action.parse(null));
        assertThrows(IllegalArgumentException.class, () -> Action.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Action.parse("logout"));
        assertThrows(IllegalArgumentException.class, () -> Action.parse(" login"));
    }

    @Test
    void itShouldRejectNonAsciiLookalikes() {
        // KELVIN SIGN (U+212A) is equal to 'k' when ignoring case with String#equalsIgnoreCase
        assertThrows(IllegalArgumentException.class, () -> Action.parse("linK"));
        // LATIN SMALL LETTER DOTLESS I (U+0131) is equal to 'i' when ignoring case with String#equalsIgnoreCase
        assertThrows(IllegalArgumentException.class, () -> Action.parse("logın"));
    }
}
