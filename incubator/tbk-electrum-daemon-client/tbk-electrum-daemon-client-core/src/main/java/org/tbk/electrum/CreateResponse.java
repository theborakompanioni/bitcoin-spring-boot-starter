package org.tbk.electrum;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.ToString;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

@Value
@Builder
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = true)
class CreateResponse {
    @JsonProperty("msg")
    String message;

    @JsonProperty("path")
    String path;

    @ToString.Exclude
    @JsonProperty("seed")
    String seed;
}
