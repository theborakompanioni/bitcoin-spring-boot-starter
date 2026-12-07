package org.tbk.electrum;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.rpc.ElectrumDaemonRpcService;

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
}
