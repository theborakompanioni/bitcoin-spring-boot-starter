package org.tbk.lnurl.simple.auth;

import org.junit.jupiter.api.Test;
import org.tbk.lnurl.auth.LnurlAuth;

import java.net.URI;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Pins down how query parameters are parsed and written.
 */
class SimpleLnurlAuthQueryTest {
    private static final String K1 = "cb5a02549b96609c99818cf587a9954da337222591df284d36db9114bd430cb3";
    private static final String KEY = "0365d6177992064a24c24213230a0c3eeb5f2047c7286391c7ead608cda473f787";
    private static final String SIG = "304402205b431db079241a09ffdf9ee1079e63518366f21948c7ca2bc7e19b03a2a4a7a60220419f0e9a44e6905f7950defdc090c17ca3464bb97a7db8905be3a527a4d3e538";

    @Test
    void createAppendsParameters() {
        assertThat(create("https://example.com/auth"),
                is("https://example.com/auth?tag=login&k1=" + K1));
        assertThat(SimpleLnurlAuth.create(URI.create("https://example.com/auth"), SimpleK1.fromHex(K1), LnurlAuth.Action.REGISTER)
                        .toLnurl().toUri().toString(),
                is("https://example.com/auth?tag=login&k1=" + K1 + "&action=register"));
    }

    @Test
    void createKeepsExistingParameters() {
        assertThat(create("https://example.com/auth?foo=bar&x=1"),
                is("https://example.com/auth?foo=bar&x=1&tag=login&k1=" + K1));
    }

    @Test
    void createFormEncodesExistingParameters() {
        assertThat(create("https://example.com/auth?q=a%20b&r=c+d&s=%2F"),
                is("https://example.com/auth?q=a+b&r=c+d&s=%2F&tag=login&k1=" + K1));
    }

    @Test
    void createKeepsParametersWithoutValueAndFragment() {
        assertThat(create("https://example.com/auth?flag"),
                is("https://example.com/auth?flag&tag=login&k1=" + K1));
        assertThat(create("https://example.com/auth?"),
                is("https://example.com/auth?tag=login&k1=" + K1));
        assertThat(create("https://example.com/auth#frag"),
                is("https://example.com/auth?tag=login&k1=" + K1 + "#frag"));
    }

    @Test
    void createRejectsReservedParametersInAnyNotation() {
        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class, () -> create("https://example.com/auth?t%61g=login"));
        assertThat(e1.getMessage(), is("Url must not include 'tag' query parameter"));

        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class, () -> create("https://example.com/auth?foo=1;tag=login"));
        assertThat(e2.getMessage(), is("Url must not include 'tag' query parameter"));
    }

    @Test
    void parseMovesAuthParametersToTheEnd() {
        assertThat(parse("https://example.com?foo=1&tag=login&k1=" + K1 + "&bar=2"),
                is("https://example.com?foo=1&bar=2&tag=login&k1=" + K1));
    }

    @Test
    void parseDecodesParameters() {
        SimpleLnurlAuth auth = SimpleLnurlAuth.parse("https://example.com?tag=login&k1=" + K1 + "&action=log%69n");
        assertThat(auth.getAction().orElseThrow(), is(LnurlAuth.Action.LOGIN));

        assertThat(parse("https://example.com?tag=login&k1=" + K1 + "&foo=%C3%A4&bar=a+b"),
                is("https://example.com?foo=%C3%A4&bar=a+b&tag=login&k1=" + K1));
    }

    @Test
    void parseAcceptsSemicolonAsSeparator() {
        assertThat(parse("https://example.com?tag=login;k1=" + K1),
                is("https://example.com?tag=login&k1=" + K1));
    }

    @Test
    void parseDropsEmptyPairsAndNames() {
        assertThat(parse("https://example.com?&&=x&tag=login&&k1=" + K1 + "&"),
                is("https://example.com?tag=login&k1=" + K1));
    }

    @Test
    void parseRejectsInvalidParameters() {
        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class, () -> parse("https://example.com?tag&k1=" + K1));
        assertThat(e1.getMessage(), is("Invalid 'tag' query parameter: Must have value 'login'"));

        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class, () -> parse("https://example.com?tag=login&k1=" + K1 + "&k1=" + K1));
        assertThat(e2.getMessage(), is("Url must include exactly one 'k1' query parameter"));

        IllegalArgumentException e3 = assertThrows(IllegalArgumentException.class, () -> parse("https://example.com?tag=login&k1=" + K1 + "&action="));
        assertThat(e3.getMessage(), is("Unknown value for lnurl-auth action: ''"));
    }

    @Test
    void signedMovesSignatureAndKeyToTheEnd() {
        assertThat(parseSigned("https://example.com?key=" + KEY + "&sig=" + SIG + "&tag=login&k1=" + K1 + "&action=auth"),
                is("https://example.com?tag=login&k1=" + K1 + "&action=auth&sig=" + SIG + "&key=" + KEY));
    }

    @Test
    void signedCreateKeepsExistingParameters() {
        SimpleLnurlAuth auth = SimpleLnurlAuth.create(URI.create("https://example.com/auth?foo=bar"), SimpleK1.fromHex(K1));
        SimpleSignedLnurlAuth signed = SimpleSignedLnurlAuth.create(auth, SimpleLinkingKey.fromHex(KEY), SimpleSignature.fromHex(SIG));

        assertThat(signed.toLnurl().toUri().toString(),
                is("https://example.com/auth?foo=bar&tag=login&k1=" + K1 + "&sig=" + SIG + "&key=" + KEY));
    }

    @Test
    void signedRejectsInvalidParameters() {
        IllegalArgumentException e1 = assertThrows(IllegalArgumentException.class,
                () -> parseSigned("https://example.com?tag=login&k1=" + K1 + "&sig=" + SIG + "&sig=" + SIG + "&key=" + KEY));
        assertThat(e1.getMessage(), is("Url must include exactly one 'sig' query parameter"));

        IllegalArgumentException e2 = assertThrows(IllegalArgumentException.class,
                () -> parseSigned("https://example.com?tag=login&k1=" + K1 + "&sig=" + SIG));
        assertThat(e2.getMessage(), is("Url must include exactly one 'key' query parameter"));
    }

    private static String create(String url) {
        return SimpleLnurlAuth.create(URI.create(url), SimpleK1.fromHex(K1)).toLnurl().toUri().toString();
    }

    private static String parse(String url) {
        return SimpleLnurlAuth.parse(url).toLnurl().toUri().toString();
    }

    private static String parseSigned(String url) {
        return SimpleSignedLnurlAuth.parse(url).toLnurl().toUri().toString();
    }
}
