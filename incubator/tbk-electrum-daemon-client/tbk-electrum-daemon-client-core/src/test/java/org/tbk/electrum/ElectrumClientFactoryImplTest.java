package org.tbk.electrum;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class ElectrumClientFactoryImplTest {

    // a non-routable address: connection attempts are usually not answered at all
    private static final URI NON_ROUTABLE_URI = URI.create("http://10.255.255.1:7000");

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
    void itShouldRejectNonPositiveConnectTimeout() {
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactoryImpl(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new ElectrumClientFactoryImpl(Duration.ofSeconds(-1)));
    }
}
