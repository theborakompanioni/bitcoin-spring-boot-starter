package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

@Value
@Builder
public class RestoreParams {

    @NonNull
    String text;

    String passphrase;

    Boolean encryptFile;

    String password;

    String walletPath;
}
