package org.tbk.electrum.bitcoinj.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.bitcoinj.base.Coin;
import org.bitcoinj.base.Sha256Hash;
import org.tbk.electrum.model.Utxo;

@Value
@Builder
public class BitcoinjUtxo {

    public static BitcoinjUtxo from(Utxo utxo) {
        return BitcoinjUtxo.builder()
                .txHash(Sha256Hash.wrap(utxo.getTxHash()))
                .txPos(utxo.getTxPos())
                .height(utxo.getHeight())
                .value(Coin.valueOf(utxo.getValue().getValue()))
                .build();
    }

    @NonNull
    Sha256Hash txHash;

    int txPos;

    long height;

    @NonNull
    Coin value;
}
