package org.tbk.electrum;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

@Value
@Builder
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = true)
class AddressBalanceResponse {

    @JsonProperty("confirmed")
    String confirmed;

    @JsonProperty("unconfirmed")
    String unconfirmed;

}
