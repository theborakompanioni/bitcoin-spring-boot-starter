package org.tbk.electrum;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ElectrumClientFactoryTest {

    // a non-routable address: connection attempts are usually not answered at all
    private static final URI NON_ROUTABLE_URI = URI.create("http://10.255.255.1:7000");

    @Test
    void itShouldConfigureTimeouts() {
        assertThat(new ElectrumClientFactory().connectTimeout(), is(Duration.ofSeconds(30)));
        assertThat(new ElectrumClientFactory().requestTimeout(), is(Duration.ofSeconds(60)));

        ElectrumClientFactory sut = new ElectrumClientFactory(Duration.ofMillis(1500), Duration.ofMillis(2500));
        assertThat(sut.connectTimeout(), is(Duration.ofMillis(1500)));
        assertThat(sut.requestTimeout(), is(Duration.ofMillis(2500)));
    }

    /**
     * Note: Depending on the network environment, the connection attempt is either not answered at all
     * (this test then verifies the connect timeout) or rejected immediately (e.g. "network unreachable").
     * In both cases, the call must not block.
     */
    @Test
    void itShouldFailFastIfDaemonIsUnreachable() {
        ElectrumClientFactory sut = new ElectrumClientFactory(Duration.ofMillis(500), Duration.ofSeconds(60));

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            try (ElectrumDaemon client = sut.create(NON_ROUTABLE_URI, "user", "password")) {
                assertThrows(ElectrumTransportException.class, client::getInfo);
            }
        });
    }

    @Test
    void itShouldRejectNonPositiveTimeouts() {
        Duration valid = Duration.ofSeconds(1);

        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactory(Duration.ZERO, valid));
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactory(Duration.ofSeconds(-1), valid));
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactory(valid, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactory(valid, Duration.ofSeconds(-1)));
        assertThrows(NullPointerException.class, () -> new ElectrumClientFactory(null, valid));
        assertThrows(NullPointerException.class, () -> new ElectrumClientFactory(valid, null));
    }
}
