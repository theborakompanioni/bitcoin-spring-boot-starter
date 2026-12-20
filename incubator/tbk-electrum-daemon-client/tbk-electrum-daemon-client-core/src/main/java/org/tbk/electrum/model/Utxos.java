package org.tbk.electrum.model;

import lombok.Builder;
import lombok.Singular;
import lombok.Value;
import org.tbk.electrum.rpc.command.AddressUnspentResponse;
import org.tbk.electrum.rpc.command.ListUnspentResponse;

import java.util.List;

@Value
@Builder
public class Utxos {

    public static Utxos fromAddressUnspent(String address, List<AddressUnspentResponse.AddressUnspentEntry> val) {
        return Utxos.builder()
                .utxos(val.stream()
                        .map(it -> Utxo.from(address, it))
                        .toList())
                .build();
    }

    public static Utxos fromUnspent(List<ListUnspentResponse.ListUnspentEntry> val) {
        return Utxos.builder()
                .utxos(val.stream()
                        .map(Utxo::from)
                        .toList())
                .build();
    }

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
