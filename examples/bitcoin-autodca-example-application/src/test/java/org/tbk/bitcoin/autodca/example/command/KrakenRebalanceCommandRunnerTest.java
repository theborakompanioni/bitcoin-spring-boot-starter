package org.tbk.bitcoin.autodca.example.command;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class KrakenRebalanceCommandRunnerTest {

    @Test
    void itShouldCalculatePercentageIndependentOfScale() {
        assertThat(KrakenRebalanceCommandRunner.percentage(new BigDecimal("1"), new BigDecimal("3")), is(new BigDecimal("33.33")));
        assertThat(KrakenRebalanceCommandRunner.percentage(new BigDecimal("2"), new BigDecimal("3")), is(new BigDecimal("66.67")));
        assertThat(KrakenRebalanceCommandRunner.percentage(new BigDecimal("0.5"), new BigDecimal("2")), is(new BigDecimal("25.00")));
        assertThat(KrakenRebalanceCommandRunner.percentage(new BigDecimal("3"), new BigDecimal("3")), is(new BigDecimal("100.00")));
        assertThat(KrakenRebalanceCommandRunner.percentage(BigDecimal.ZERO, new BigDecimal("3")), is(new BigDecimal("0.00")));
    }

    @Test
    void itShouldNotFailOnZeroTotal() {
        assertThat(KrakenRebalanceCommandRunner.percentage(BigDecimal.ZERO, BigDecimal.ZERO), is(new BigDecimal("0.00")));
    }
}
