package org.tbk.electrum;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.tbk.electrum.config.ElectrumDaemonJsonrpcClientProperties;

import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest(classes = ElectrumClientTestApplication.class)
class ElectrumClientStarterTest {

    @Autowired(required = false)
    private ElectrumDaemonJsonrpcClientProperties properties;

    @Autowired(required = false)
    private ElectrumDaemon client;

    @Test
    void propertiesPresent() {
        assertThat(properties, is(notNullValue()));

        assertThat(properties.isEnabled(), is(true));
        assertThat(properties.getRpchost(), is("http://localhost"));
        assertThat(properties.getRpcport(), is(7000));
        assertThat(properties.getRpcuser(), is("user"));
        assertThat(properties.getRpcpassword(), is("correct horse battery staple"));
        assertThat(properties.getConnectTimeout(), is(Duration.ofSeconds(30)));
        assertThat(properties.getRequestTimeout(), is(Duration.ofSeconds(60)));
    }

    @Test
    void clientPresent() {
        assertThat(client, is(notNullValue()));
    }
}
