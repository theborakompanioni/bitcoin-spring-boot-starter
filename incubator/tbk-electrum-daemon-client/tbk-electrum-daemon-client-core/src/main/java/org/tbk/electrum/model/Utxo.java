package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.rpc.command.AddressUnspentResponse;
import org.tbk.electrum.rpc.command.ListUnspentResponse;

import javax.annotation.Nullable;
import java.util.Optional;

@Value
@Builder
public class Utxo {
    public static Utxo from(String address, AddressUnspentResponse.AddressUnspentEntry val) {
        return Utxo.builder()
                .height(val.getHeight())
                .txHash(val.getTxHash())
                .txPos(val.getTxPos())
                .value(TxoValue.of(val.getValue()))
                .address(address)
                .build();
    }

    public static Utxo from(ListUnspentResponse.ListUnspentEntry val) {
        return Utxo.builder()
                .height(val.getHeight())
                .txHash(val.getPrevoutHash())
                .txPos(val.getPrevoutN())
                .value(TxoValue.ofBtc(val.getValue()))
                .address(val.getAddress())
                .build();
    }

    long height;

    @NonNull
    String txHash;

    int txPos;

    @NonNull
    TxoValue value;

    @Nullable
    String address;

    public Outpoint getOutpoint() {
        return Outpoint.of(txHash, txPos);
    }

    public Optional<String> getAddress() {
        return Optional.ofNullable(address);
    }
}
