package org.tbk.electrum.bitcoinj;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.ScriptType;
import org.bitcoinj.crypto.ECKey;
import org.bitcoinj.params.RegTestParams;
import org.junit.jupiter.api.Test;
import org.tbk.electrum.ElectrumClient;

import java.util.HexFormat;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.*;

class BitcoinjElectrumClientTest {

    @Test
    void itShouldForwardWalletPathWhenFetchingPublicKeys() {
        ECKey key = new ECKey();
        Address address = key.toAddress(ScriptType.P2WPKH, RegTestParams.get().network());

        ElectrumClient delegate = mock(ElectrumClient.class);
        when(delegate.getPublicKeys(address.toString(), "/wallet")).thenReturn(List.of(HexFormat.of().formatHex(key.getPubKey())));

        BitcoinjElectrumClient sut = new BitcoinjElectrumClient(RegTestParams.get(), delegate);
        List<ECKey> publicKeys = sut.getPublicKeys(address, "/wallet");

        assertThat(publicKeys.stream().map(ECKey::getPubKeyPoint).toList(), contains(key.getPubKeyPoint()));
    }
}
