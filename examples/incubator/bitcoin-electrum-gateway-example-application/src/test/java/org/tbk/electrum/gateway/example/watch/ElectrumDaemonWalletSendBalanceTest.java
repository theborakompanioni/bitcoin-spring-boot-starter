package org.tbk.electrum.gateway.example.watch;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.ElectrumClient;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.model.OnchainSummary;
import org.tbk.electrum.model.SimpleRawTx;
import org.tbk.electrum.model.SimpleTxoValue;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ElectrumDaemonWalletSendBalanceTest {

    private static OnchainSummary summary(long incoming) {
        OnchainSummary summary = mock(OnchainSummary.class);
        when(summary.getIncoming()).thenReturn(SimpleTxoValue.of(incoming));
        when(summary.getEndBalance()).thenReturn(SimpleTxoValue.of(incoming));
        return summary;
    }

    @Test
    void itShouldRetrySweepAfterFailedBroadcast() {
        ElectrumClient client = mock(ElectrumClient.class);
        OnchainSummary initial = summary(1_000);
        OnchainSummary deposit = summary(2_000);
        when(client.getOnchainCapitalGains(any())).thenReturn(initial, deposit, deposit, deposit);
        when(client.createTransaction(any())).thenReturn(SimpleRawTx.builder().hex("00").signed(false).build());
        when(client.signTransaction(any())).thenReturn(SimpleRawTx.builder().hex("01").signed(true).build());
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
