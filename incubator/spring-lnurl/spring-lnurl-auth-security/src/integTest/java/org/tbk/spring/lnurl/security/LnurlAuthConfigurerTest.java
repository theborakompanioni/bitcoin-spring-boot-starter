package org.tbk.spring.lnurl.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.tbk.lnurl.auth.K1Manager;
import org.tbk.lnurl.auth.SimpleK1Manager;
import org.tbk.spring.lnurl.security.test.shared.TestPairingService;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Validation of the configuration - the resulting filter chains are tested with the test applications.
 */
class LnurlAuthConfigurerTest {

    private final K1Manager k1Manager = new SimpleK1Manager();

    private final LnurlAuthUserPairingService pairingService = new TestPairingService(new InMemoryUserDetailsManager());

    @Test
    void itShouldRequireK1ManagerAndPairingService() {
        assertThrows(NullPointerException.class, () -> LnurlAuthConfigurer.create(null, pairingService));
        assertThrows(NullPointerException.class, () -> LnurlAuthConfigurer.create(k1Manager, null));
    }

    @Test
    void itShouldRejectNullLnurlAuthFactory() {
        LnurlAuthConfigurer sut = LnurlAuthConfigurer.create(k1Manager, pairingService);

        assertThrows(NullPointerException.class, () -> sut.loginPageEndpoint(it -> it.lnurlAuthFactory(null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "relative", "/path?query=1", "/path#fragment"})
    void itShouldRejectBaseUriThatIsNotAPlainPath(String baseUri) {
        LnurlAuthConfigurer sut = LnurlAuthConfigurer.create(k1Manager, pairingService);

        assertThrows(IllegalArgumentException.class, () -> sut.walletEndpoint(it -> it.baseUri(baseUri)));
        assertThrows(IllegalArgumentException.class, () -> sut.sessionEndpoint(it -> it.baseUri(baseUri)));
        assertThrows(IllegalArgumentException.class, () -> sut.sessionEventsEndpoint(it -> it.baseUri(baseUri)));
        assertThrows(IllegalArgumentException.class, () -> sut.loginPageEndpoint(it -> it.baseUri(baseUri)));
    }
}
