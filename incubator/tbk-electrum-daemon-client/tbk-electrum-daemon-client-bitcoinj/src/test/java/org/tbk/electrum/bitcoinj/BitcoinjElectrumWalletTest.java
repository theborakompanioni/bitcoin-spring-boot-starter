package org.tbk.electrum.bitcoinj;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.ScriptType;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.crypto.ECKey;
import org.bitcoinj.params.RegTestParams;
import org.junit.jupiter.api.Test;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.ElectrumWallet;
import org.tbk.electrum.model.RawTx;

import java.util.HexFormat;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BitcoinjElectrumWalletTest {

    @Test
    void itShouldPassWalletPathAndPassword() {
        ElectrumDaemon daemon = mock(ElectrumDaemon.class);
        ElectrumWallet wallet = mock(ElectrumWallet.class);
        when(daemon.wallet("/wallet", "password")).thenReturn(wallet);

        BitcoinjElectrumWallet sut = new BitcoinjElectrumClient(RegTestParams.get(), daemon).wallet("/wallet", "password");

        assertThat(sut.delegate(), is(wallet));
    }

    @Test
    void itShouldMapPublicKeys() {
        ECKey key = new ECKey();
        Address address = key.toAddress(ScriptType.P2WPKH, RegTestParams.get().network());

        ElectrumWallet wallet = mock(ElectrumWallet.class);
        when(wallet.getPublicKeys(address.toString())).thenReturn(List.of(HexFormat.of().formatHex(key.getPubKey())));

        BitcoinjElectrumWallet sut = new BitcoinjElectrumWallet(RegTestParams.get(), wallet);
        List<ECKey> publicKeys = sut.getPublicKeys(address);

        assertThat(publicKeys.stream().map(ECKey::getPubKeyPoint).toList(), contains(key.getPubKeyPoint()));
    }

    @Test
    void itShouldRejectIncompleteTransaction() {
        Sha256Hash txid = Sha256Hash.ZERO_HASH;
        ElectrumWallet wallet = mock(ElectrumWallet.class);
        when(wallet.getRawTransaction(txid.toString())).thenReturn(RawTx.fromHexOrBase64("cHNidP8="));

        BitcoinjElectrumWallet sut = new BitcoinjElectrumWallet(RegTestParams.get(), wallet);

        assertThrows(IllegalStateException.class, () -> sut.getTransaction(txid));
    }
}
