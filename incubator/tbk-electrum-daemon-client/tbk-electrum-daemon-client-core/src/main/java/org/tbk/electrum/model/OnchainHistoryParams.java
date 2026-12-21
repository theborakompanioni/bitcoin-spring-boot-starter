package org.tbk.electrum.model;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class OnchainHistoryParams {

    Integer year;

    Integer fromHeight;

    Integer toHeight;
}
