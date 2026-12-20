package org.tbk.electrum.rpc.command;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class OnchainHistoryParams {

    Integer year;

    Integer fromHeight;

    Integer toHeight;

    String walletPath;
}
