package org.tbk.electrum;

import org.tbk.electrum.model.*;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class FeerateTest {

    @Test
    void itShouldKeepDaemonValueExactly() {
        Feerate feerate = ResponseMapper.toFeerate(GetFeerateResponse.builder()
                .policy("feerate:1234")
                .satPerKvb(1234L)
                .build());

        assertThat(feerate.getPolicy(), is("feerate:1234"));
        assertThat(feerate.getSatPerKvbyte(), is(1234L));
        assertThat(feerate.getSatPerVbyte(), is(new BigDecimal("1.234")));
    }

    @Test
    void itShouldConvertSmallValuesWithoutRounding() {
        Feerate feerate = Feerate.builder()
                .policy("feerate:1")
                .satPerKvbyte(1L)
                .build();

        assertThat(feerate.getSatPerVbyte(), is(new BigDecimal("0.001")));
    }
}
