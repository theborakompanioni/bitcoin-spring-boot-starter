package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;

@Value
@Builder
public class Wallet {

    @ToString.Exclude
    @NonNull
    Seed seed;

    @NonNull
    String path;
}
