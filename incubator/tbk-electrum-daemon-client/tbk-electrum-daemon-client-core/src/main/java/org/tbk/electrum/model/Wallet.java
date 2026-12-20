package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.rpc.command.CreateResponse;

@Value
@Builder
public class Wallet {
    public static Wallet from(CreateResponse val) {
        return Wallet.builder()
                .seed(Seed.fromPhrase(val.getSeed()))
                .path(val.getPath())
                .build();
    }

    @NonNull
    Seed seed;

    @NonNull
    String path;
}
