package org.tbk.electrum.bitcoinj;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.ScriptType;
import org.bitcoinj.crypto.ECKey;
import org.bitcoinj.params.RegTestParams;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.tbk.electrum.ElectrumClient;
import org.tbk.electrum.bitcoinj.common.GetPubkeysParams;

import java.util.HexFormat;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BitcoinjElectrumClientImplTest {

    @Test
    void itShouldForwardWalletPathWhenFetchingPublicKeys() {
        ECKey key = new ECKey();
        Address address = key.toAddress(ScriptType.P2WPKH, RegTestParams.get().network());

        ElectrumClient delegate = mock(ElectrumClient.class);
        when(delegate.getPublicKeys(any())).thenReturn(List.of(HexFormat.of().formatHex(key.getPubKey())));

        BitcoinjElectrumClientImpl sut = new BitcoinjElectrumClientImpl(RegTestParams.get(), delegate);
        List<ECKey> publicKeys = sut.getPublicKeys(GetPubkeysParams.builder()
                .address(address)
                .walletPath("/wallet")
                .build());

        ArgumentCaptor<org.tbk.electrum.rpc.command.GetPubkeysParams> captor =
                ArgumentCaptor.forClass(org.tbk.electrum.rpc.command.GetPubkeysParams.class);
        verify(delegate).getPublicKeys(captor.capture());

        assertThat(captor.getValue().getAddress(), is(address.toString()));
        assertThat(captor.getValue().getWalletPath(), is("/wallet"));
        assertThat(publicKeys.stream().map(ECKey::getPubKeyPoint).toList(), contains(key.getPubKeyPoint()));
    }
}
