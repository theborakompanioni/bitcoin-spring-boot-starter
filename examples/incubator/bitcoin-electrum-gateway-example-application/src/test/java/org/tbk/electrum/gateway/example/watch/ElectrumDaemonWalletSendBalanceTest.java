package org.tbk.electrum.gateway.example.watch;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.ElectrumWallet;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.model.OnchainSummary;
import org.tbk.electrum.model.RawTx;
import org.tbk.electrum.model.TxoValue;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ElectrumDaemonWalletSendBalanceTest {

    private static OnchainSummary summary(long incoming) {
        OnchainSummary summary = mock(OnchainSummary.class);
        when(summary.getIncoming()).thenReturn(TxoValue.of(incoming));
        when(summary.getEndBalance()).thenReturn(TxoValue.of(incoming));
        return summary;
    }

    @Test
    void itShouldRetrySweepAfterFailedBroadcast() {
        ElectrumDaemon client = mock(ElectrumDaemon.class);
        ElectrumWallet wallet = mock(ElectrumWallet.class);
        when(client.wallet(any(WalletParams.class))).thenReturn(wallet);
        OnchainSummary initial = summary(1_000);
        OnchainSummary deposit = summary(2_000);
        when(wallet.getOnchainCapitalGains()).thenReturn(initial, deposit, deposit, deposit);
        when(wallet.createUnsignedTransaction(any())).thenReturn(RawTx.builder().hex("00").signed(false).build());
        when(wallet.signTransaction(any())).thenReturn(RawTx.builder().hex("01").signed(true).build());
        when(client.broadcast(any()))
                .thenThrow(new IllegalStateException("simulated broadcast error"))
                .thenReturn("txid");

        WalletParams walletParams = mock(WalletParams.class);
        when(walletParams.getWalletPath()).thenReturn("/wallet");

        ElectrumDaemonWalletSendBalance sut = new ElectrumDaemonWalletSendBalance(client, ElectrumDaemonWalletSendBalance.Options.builder()
                .walletParams(walletParams)
                .destinationAddress("bcrt1qdestination")
                .build());

        assertThat("first run only remembers the initial value", sut.call(), is(false));
        assertThat("broadcast fails", sut.call(), is(false));
        assertThat("failed sweep is retried", sut.call(), is(true));
        assertThat("no new deposit", sut.call(), is(false));

        verify(client, times(2)).broadcast(any());
    }
}
