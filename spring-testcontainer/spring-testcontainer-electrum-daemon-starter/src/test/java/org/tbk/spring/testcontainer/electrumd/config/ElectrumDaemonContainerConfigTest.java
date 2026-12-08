package org.tbk.spring.testcontainer.electrumd.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class ElectrumDaemonContainerConfigTest {

    @Test
    void startupTimeoutHasDefaultValue() {
        ElectrumDaemonContainerConfig config = ElectrumDaemonContainerConfig.builder().build();

        assertThat(config.getStartupTimeout(), is(Optional.of(Duration.ofMinutes(5))));
    }

    @Test
    void startupTimeoutCanBeUnset() {
        ElectrumDaemonContainerConfig config = ElectrumDaemonContainerConfig.builder()
                .startupTimeout(null)
                .build();

        assertThat(config.getStartupTimeout(), is(Optional.empty()));
    }
}
