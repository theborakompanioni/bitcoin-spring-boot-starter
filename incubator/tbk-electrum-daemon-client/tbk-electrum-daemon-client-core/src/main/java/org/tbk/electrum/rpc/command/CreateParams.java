package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class CreateParams {

    String passphrase;

    Boolean encryptFile;

    String seedType;

    String password;

    String walletPath;
}
