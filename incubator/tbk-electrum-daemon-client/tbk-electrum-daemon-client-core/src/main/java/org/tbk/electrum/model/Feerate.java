package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import java.math.BigDecimal;

@Value
@Builder
public class Feerate {

    @NonNull
    String policy;

    /**
     * The fee rate as reported by electrum.
     */
    long satPerKvbyte;

    public BigDecimal getSatPerVbyte() {
        return BigDecimal.valueOf(satPerKvbyte, 3);
    }
}
