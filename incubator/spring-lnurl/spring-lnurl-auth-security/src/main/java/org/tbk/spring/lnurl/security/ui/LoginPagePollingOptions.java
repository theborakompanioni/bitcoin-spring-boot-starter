package org.tbk.spring.lnurl.security.ui;

import org.springframework.util.Assert;

import java.time.Duration;

import static java.util.Objects.requireNonNull;

/**
 * Configures how the default login page polls the session endpoint while waiting for a wallet to sign the challenge.
 *
 * @param initialDelay delay before the first attempt - users first need to scan the qr code with their wallet
 * @param interval     delay between attempts (at least 100 milliseconds)
 * @param maxAttempts  number of attempts before the page gives up and shows a timeout message
 */
public record LoginPagePollingOptions(Duration initialDelay, Duration interval, int maxAttempts) {
    private static final Duration MIN_INTERVAL = Duration.ofMillis(100);

    /**
     * Returns the default options: an initial delay and interval of 3 seconds and at most 100 attempts.
     *
     * @return the default options
     */
    public static LoginPagePollingOptions defaults() {
        return new LoginPagePollingOptions(Duration.ofSeconds(3), Duration.ofSeconds(3), 100);
    }

    public LoginPagePollingOptions {
        requireNonNull(initialDelay, "'initialDelay' must not be null");
        requireNonNull(interval, "'interval' must not be null");
        // browsers execute timers with delays above Integer.MAX_VALUE milliseconds immediately
        Assert.isTrue(!initialDelay.isNegative() && initialDelay.toMillis() <= Integer.MAX_VALUE,
                "'initialDelay' must be between 0 and %d milliseconds".formatted(Integer.MAX_VALUE));
        Assert.isTrue(interval.compareTo(MIN_INTERVAL) >= 0 && interval.toMillis() <= Integer.MAX_VALUE,
                "'interval' must be between %d and %d milliseconds".formatted(MIN_INTERVAL.toMillis(), Integer.MAX_VALUE));
        Assert.isTrue(maxAttempts > 0, "'maxAttempts' must be positive");
    }
}
