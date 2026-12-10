package org.tbk.spring.lnurl.security.ui;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginPagePollingOptionsTest {

    @Test
    void itShouldValidateOptions() {
        assertThrows(IllegalArgumentException.class, () -> new LoginPagePollingOptions(Duration.ofMillis(-1), Duration.ofSeconds(1), 1));
        assertThrows(IllegalArgumentException.class, () -> new LoginPagePollingOptions(Duration.ZERO, Duration.ofMillis(99), 1));
        assertThrows(IllegalArgumentException.class, () -> new LoginPagePollingOptions(Duration.ZERO, Duration.ofDays(30), 1));
        assertThrows(IllegalArgumentException.class, () -> new LoginPagePollingOptions(Duration.ofDays(30), Duration.ofSeconds(1), 1));
        assertThrows(IllegalArgumentException.class, () -> new LoginPagePollingOptions(Duration.ZERO, Duration.ofSeconds(1), 0));

        LoginPagePollingOptions minimal = new LoginPagePollingOptions(Duration.ZERO, Duration.ofMillis(100), 1);
        assertThat(minimal.interval(), is(Duration.ofMillis(100)));
    }

    @Test
    void itShouldProvideDefaults() {
        LoginPagePollingOptions defaults = LoginPagePollingOptions.defaults();

        assertThat(defaults.initialDelay(), is(Duration.ofSeconds(3)));
        assertThat(defaults.interval(), is(Duration.ofSeconds(3)));
        assertThat(defaults.maxAttempts(), is(100));
    }
}
