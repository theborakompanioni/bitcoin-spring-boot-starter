package org.tbk.electrum.common;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.NonNull;
import lombok.ToString;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.util.Optional;

@Value
@Builder
@Jacksonized
public class WalletParams {
    @NonNull
    @JsonProperty("wallet_path")
    String walletPath;

    @ToString.Exclude
    @JsonIgnore
    String password;

    @JsonIgnore
    public Optional<String> getPassword() {
        return Optional.ofNullable(password);
    }
}
