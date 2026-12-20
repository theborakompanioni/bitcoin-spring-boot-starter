package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class OnchainCapitalGainsParams {

    Long year;

    String walletPath;
}
