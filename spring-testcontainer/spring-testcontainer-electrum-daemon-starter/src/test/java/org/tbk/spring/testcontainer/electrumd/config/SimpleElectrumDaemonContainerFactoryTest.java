package org.tbk.spring.testcontainer.electrumd.config;

import org.junit.jupiter.api.Test;
import org.tbk.spring.testcontainer.electrumd.config.ElectrumDaemonContainerConfig.WalletParams;

import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.arrayContaining;
import static org.hamcrest.Matchers.is;

class SimpleElectrumDaemonContainerFactoryTest {

    @Test
    void itShouldPassPasswordAsSeparateArguments() {
        WalletParams wallet = WalletParams.builder()
                .walletPath("/home/electrum/wallet")
                .password("correct horse")
                .build();

        assertThat(SimpleElectrumDaemonContainerFactory.loadWalletCommand(wallet), arrayContaining(
                "-w/home/electrum/wallet", "load_wallet", "--password", "correct horse"
        ));
    }

    @Test
    void itShouldOmitPasswordIfAbsent() {
        WalletParams wallet = WalletParams.builder()
                .walletPath("/home/electrum/wallet")
                .build();

        assertThat(SimpleElectrumDaemonContainerFactory.loadWalletCommand(wallet), arrayContaining(
                "-w/home/electrum/wallet", "load_wallet"
        ));
    }

    @Test
    void itShouldOnlyAddNetworkFlagForTestNetworks() {
        assertThat(SimpleElectrumDaemonContainerFactory.networkFlag("regtest"), is(Optional.of("--regtest")));
        assertThat(SimpleElectrumDaemonContainerFactory.networkFlag("testnet"), is(Optional.of("--testnet")));
        // electrum has no "--mainnet" flag
        assertThat(SimpleElectrumDaemonContainerFactory.networkFlag("mainnet"), is(Optional.empty()));
        assertThat(SimpleElectrumDaemonContainerFactory.networkFlag(""), is(Optional.empty()));
        assertThat(SimpleElectrumDaemonContainerFactory.networkFlag(null), is(Optional.empty()));
    }
}
