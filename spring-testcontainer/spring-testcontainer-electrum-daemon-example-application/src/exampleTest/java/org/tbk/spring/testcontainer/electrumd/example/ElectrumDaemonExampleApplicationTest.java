package org.tbk.spring.testcontainer.electrumd.example;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.model.Balance;
import org.tbk.spring.testcontainer.electrumd.ElectrumDaemonContainer;
import org.tbk.spring.testcontainer.test.MoreTestcontainerTestUtil;

import java.time.Duration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ElectrumDaemonExampleApplicationTest {

    @Autowired(required = false)
    private ElectrumDaemonContainer<?> container;

    @Autowired(required = false)
    private ElectrumDaemon electrumClient;

    @Test
    @Order(1)
    void contextLoads() {
        assertThat(container, is(notNullValue()));
        assertThat(container.isRunning(), is(true));

        Boolean ranForMinimumDuration = MoreTestcontainerTestUtil.ranForMinimumDuration(container).block();

        assertThat("container ran for the minimum amount of time to be considered healthy", ranForMinimumDuration, is(true));
    }

    @Test
    void clientIsConnected() throws Exception {
        assertThat(electrumClient.awaitServerConnection(Duration.ofSeconds(10)), is(true));

        assertThat(electrumClient.isConnected(), is(true));

        // triggers a lookup on the server
        String address = electrumClient.wallet("/home/electrum/.electrum/regtest/wallets/default_wallet").createNewAddress();
        assertThat(electrumClient.getAddressBalance(address), is(Balance.zero()));
    }

}
