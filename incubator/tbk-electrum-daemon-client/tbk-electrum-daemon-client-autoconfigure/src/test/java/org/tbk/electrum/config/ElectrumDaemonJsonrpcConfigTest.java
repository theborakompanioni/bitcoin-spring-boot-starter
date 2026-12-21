package org.tbk.electrum.config;

import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ElectrumDaemonJsonrpcConfigTest {

    private static ElectrumDaemonJsonrpcConfigBuilder validBuilder() {
        return new ElectrumDaemonJsonrpcConfigBuilder()
                .host("http://localhost")
                .port(7000)
                .username("user")
                .password("s3cr3t");
    }

    @Test
    void itShouldNotExposePasswordInToString() {
        ElectrumDaemonJsonrpcConfig config = validBuilder().build();

        assertThat(config.toString(), not(containsString("s3cr3t")));
        assertThat(config.toString(), containsString("user"));
    }

    @Test
    void itShouldBuildConfig() {
        ElectrumDaemonJsonrpcConfig config = validBuilder()
                .host("https://127.0.0.1")
                .connectTimeout(Duration.ofSeconds(1))
                .requestTimeout(Duration.ofSeconds(2))
                .build();

        assertThat(config.getUri(), is(URI.create("https://127.0.0.1:7000")));
        assertThat(config.getUsername(), is("user"));
        assertThat(config.getPassword(), is("s3cr3t"));
        assertThat(config.getConnectTimeout(), is(Duration.ofSeconds(1)));
        assertThat(config.getRequestTimeout(), is(Duration.ofSeconds(2)));
    }

    @Test
    void itShouldRejectInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new ElectrumDaemonJsonrpcConfigBuilder().port(7000).build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().host(" ").build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().host("localhost").build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().host("ftp://localhost").build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().host("http://").build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().port(0).build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().port(65536).build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().connectTimeout(Duration.ZERO).build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().requestTimeout(Duration.ofSeconds(-1)).build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().username(null).build());
        assertThrows(IllegalArgumentException.class, () -> validBuilder().password(null).build());
    }
}
