package org.tbk.electrum.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class Utxos {



    @Singular("addUtxo")
    List<Utxo> utxos;

    public boolean isEmpty() {
        return utxos.isEmpty();
    }

    public TxoValue getValue() {
        return TxoValue.of(utxos.stream()
                .map(Utxo::getValue)
                .mapToLong(TxoValue::getValue)
                .sum());
    }
}
