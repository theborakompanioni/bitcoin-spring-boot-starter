package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;
import org.tbk.electrum.rpc.command.GetFeerateResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Value
@Builder
public class Feerate {
    public static Feerate from(GetFeerateResponse val) {
        return Feerate.builder()
                .policy(val.getPolicy())
                .satPerVbyte(BigDecimal.valueOf(val.getSatPerKvb())
                        .divide(BigDecimal.valueOf(1_000), 2, RoundingMode.UP))
                .build();
    }

    @NonNull
    String policy;

    @NonNull
    BigDecimal satPerVbyte;

    public BigDecimal getSatPerKvbyte() {
        return satPerVbyte.multiply(BigDecimal.valueOf(1_000));
    }
}
