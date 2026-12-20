package org.tbk.electrum.bitcoinj.model;

import lombok.NonNull;
import lombok.Value;
import org.bitcoinj.base.Coin;
import org.tbk.electrum.model.Utxos;

import java.util.List;

@Value
public class BitcoinjUtxos {

    public static BitcoinjUtxos from(Utxos utxos) {
        return new BitcoinjUtxos(utxos.getUtxos().stream()
                .map(BitcoinjUtxo::from)
                .toList());
    }

    @NonNull
    List<BitcoinjUtxo> utxos;

    public boolean isEmpty() {
        return utxos.isEmpty();
    }

    public Coin getValue() {
        return utxos.stream()
                .map(BitcoinjUtxo::getValue)
                .reduce(Coin.ZERO, Coin::add);
    }
}
