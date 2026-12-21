package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;

@Value
@Builder
public class RestoreParams {

    @ToString.Exclude
    @NonNull
    String text;

    @ToString.Exclude
    String passphrase;

    Boolean encryptFile;

    @ToString.Exclude
    String password;

    String walletPath;
}
