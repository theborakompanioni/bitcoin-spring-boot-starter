package org.tbk.electrum;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.model.RawTx;
import org.tbk.electrum.model.Wallet;
import org.tbk.electrum.rpc.ElectrumDaemonRpcService;
import org.tbk.electrum.rpc.command.CreateParams;
import org.tbk.electrum.rpc.command.CreateResponse;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ElectrumClientImplTest {

    @Test
    void itShouldCloseTransportResource() throws Exception {
        AutoCloseable transportResource = mock(AutoCloseable.class);

        ElectrumClientImpl sut = new ElectrumClientImpl(mock(ElectrumDaemonRpcService.class), transportResource);
        sut.close();

        verify(transportResource, times(1)).close();
    }

    @Test
    void itShouldNotFailIfClosingTransportResourceFails() throws Exception {
        AutoCloseable transportResource = mock(AutoCloseable.class);
        doThrow(new IllegalStateException("simulated")).when(transportResource).close();

        ElectrumClientImpl sut = new ElectrumClientImpl(mock(ElectrumDaemonRpcService.class), transportResource);
        sut.close();

        verify(transportResource, times(1)).close();
    }

    @Test
    void itShouldCloseWithoutTransportResource() {
        ElectrumClientImpl sut = new ElectrumClientImpl(mock(ElectrumDaemonRpcService.class));
        sut.close();
    }

    @Test
    void itShouldReportFinalizedHexTransactionAsSigned() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        // a (truncated) hex serialized transaction
        when(rpc.gettransaction("txid", "wallet")).thenReturn("0200000001");

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);
        RawTx rawTx = sut.getRawTransaction("txid", "wallet");

        assertThat(rawTx.getHex(), is("0200000001"));
        assertThat(rawTx.isUnsigned(), is(false));
    }

    @Test
    void itShouldReportPsbtAsUnsigned() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        // base64 encoded psbt magic bytes ("psbt" + 0xff)
        when(rpc.gettransaction("txid", null)).thenReturn("cHNidP8=");

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);
        RawTx rawTx = sut.getRawTransaction("txid", null);

        assertThat(rawTx.getHex(), is("70736274ff"));
        assertThat(rawTx.isUnsigned(), is(true));
    }

    @Test
    void itShouldReportPartiallySignedPsbtAsUnsigned() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        // base64 encoded psbt magic bytes ("psbt" + 0xff) + one more byte
        when(rpc.signtransaction("70736274", null, "wallet")).thenReturn("cHNidP8A");

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);
        RawTx rawTx = sut.signTransaction(RawTx.builder().hex("70736274").build(), "wallet", null);

        assertThat(rawTx.getHex(), is("70736274ff00"));
        assertThat(rawTx.isUnsigned(), is(true));
    }

    @Test
    void itShouldReportFinalizedTransactionAsSigned() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        when(rpc.signtransaction("70736274ff00", null, "wallet")).thenReturn("0200000001");

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);
        RawTx rawTx = sut.signTransaction(RawTx.builder().hex("70736274ff00").build(), "wallet", null);

        assertThat(rawTx.getHex(), is("0200000001"));
        assertThat(rawTx.isUnsigned(), is(false));
    }

    @Test
    void itShouldRejectUnchangedTransaction() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        when(rpc.signtransaction("70736274ff00", null, null)).thenReturn("cHNidP8A");

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);

        assertThrows(IllegalStateException.class, () -> sut.signTransaction(RawTx.builder().hex("70736274ff00").build(), null, null));
    }

    @Test
    void itShouldPassWalletPathWhenSigningMessages() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        when(rpc.signmessage("address", "message", "password", "/wallet")).thenReturn("signature");

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);

        assertThat(sut.signMessage("address", "message", "/wallet", "password"), is("signature"));
    }

    @Test
    void itShouldCreateUnencryptedWalletWithoutPassword() {
        ElectrumDaemonRpcService rpc = mock(ElectrumDaemonRpcService.class);
        when(rpc.create(any(), any(), any(), any(), any())).thenReturn(CreateResponse.builder()
                .seed("abandon ability")
                .path("/wallet")
                .build());

        ElectrumClientImpl sut = new ElectrumClientImpl(rpc);
        Wallet wallet = sut.createWallet(CreateParams.builder()
                .walletPath("/wallet")
                .encryptFile(false)
                .build());

        assertThat(wallet.getPath(), is("/wallet"));
        verify(rpc).create(null, false, null, null, "/wallet");
    }

    @Test
    void itShouldRejectEncryptedWalletWithoutPassword() {
        ElectrumClientImpl sut = new ElectrumClientImpl(mock(ElectrumDaemonRpcService.class));

        assertThrows(IllegalArgumentException.class, () -> sut.createWallet(CreateParams.builder()
                .walletPath("/wallet")
                .encryptFile(true)
                .build()));
    }
}
