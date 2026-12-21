package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.ToString;
import lombok.Value;

@Value
@Builder
public class CreateParams {

    @ToString.Exclude
    String passphrase;

    Boolean encryptFile;

    String seedType;

    @ToString.Exclude
    String password;

    String walletPath;
}
