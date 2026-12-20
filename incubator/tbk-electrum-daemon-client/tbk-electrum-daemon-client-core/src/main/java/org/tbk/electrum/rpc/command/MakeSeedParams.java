package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class MakeSeedParams {
    String seedType;

    String language;

    Integer nbits;
}
