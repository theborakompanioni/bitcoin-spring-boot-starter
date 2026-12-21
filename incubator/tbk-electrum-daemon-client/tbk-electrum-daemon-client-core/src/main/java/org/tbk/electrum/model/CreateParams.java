package org.tbk.electrum.model;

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
