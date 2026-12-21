package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.rpc.command.GetFeerateResponse;

import java.math.BigDecimal;

@Value
@Builder
public class Feerate {
    public static Feerate from(GetFeerateResponse val) {
        return Feerate.builder()
                .policy(val.getPolicy())
                .satPerKvbyte(val.getSatPerKvb())
                .build();
    }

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
