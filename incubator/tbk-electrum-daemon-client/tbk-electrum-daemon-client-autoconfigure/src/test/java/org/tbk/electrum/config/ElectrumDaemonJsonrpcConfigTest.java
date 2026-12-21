package org.tbk.electrum.config;

import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

class ElectrumDaemonJsonrpcConfigTest {

    @Test
    void itShouldNotExposePasswordInToString() {
        ElectrumDaemonJsonrpcConfig config = new ElectrumDaemonJsonrpcConfig(URI.create("http://localhost:7000"), "user", "s3cr3t");

        assertThat(config.toString(), not(containsString("s3cr3t")));
        assertThat(config.toString(), containsString("user"));
    }
}
