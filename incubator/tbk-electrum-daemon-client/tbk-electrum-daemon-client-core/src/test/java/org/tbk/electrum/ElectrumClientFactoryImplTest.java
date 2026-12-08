package org.tbk.electrum;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ElectrumClientFactoryImplTest {

    // a non-routable address: connection attempts are usually not answered at all
    private static final URI NON_ROUTABLE_URI = URI.create("http://10.255.255.1:7000");

    @Test
    void itShouldConfigureConnectTimeout() {
        assertThat(new ElectrumClientFactoryImpl().requestConfig().getConnectTimeout(), is(30_000));
        assertThat(new ElectrumClientFactoryImpl(Duration.ofMillis(1500)).requestConfig().getConnectTimeout(), is(1500));
    }

    /**
     * Note: Depending on the network environment, the connection attempt is either not answered at all
     * (this test then verifies the connect timeout) or rejected immediately (e.g. "network unreachable").
     * In both cases, the call must not block.
     */
    @Test
    void itShouldFailFastIfDaemonIsUnreachable() {
        ElectrumClientFactory sut = new ElectrumClientFactoryImpl(Duration.ofMillis(500));

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            try (ElectrumClient client = sut.create(NON_ROUTABLE_URI, "user", "password")) {
                assertThrows(Exception.class, client::getInfo);
            }
        });
    }

    @Test
    void itShouldRejectConnectTimeoutBelowOneMillisecond() {
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactoryImpl(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactoryImpl(Duration.ofNanos(999_999)));
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactoryImpl(Duration.ofSeconds(-1)));
    }

    @Test
    void itShouldRejectConnectTimeoutExceedingIntegerMillis() {
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactoryImpl(Duration.ofMillis(Integer.MAX_VALUE + 1L)));

        ElectrumClientFactoryImpl sut = new ElectrumClientFactoryImpl(Duration.ofMillis(Integer.MAX_VALUE));
        assertThat(sut.requestConfig().getConnectTimeout(), is(Integer.MAX_VALUE));
    }
}
