package org.tbk.bitcoin.example.payreq.exchangerate;

import org.javamoney.moneta.spi.DefaultNumberValue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.bitcoin.example.payreq.common.Currencies;

import javax.money.convert.RateType;
import java.math.BigDecimal;
import java.time.Instant;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

@SpringBootTest
@ActiveProfiles("test")
class ExchangeRatesTest {

    @Autowired
    private ExchangeRates sut;

    @Test
    void itShouldDeleteExchangeRatesCreatedBeforeThreshold() {
        ExchangeRate exchangeRate = sut.save(newExchangeRate());
        Instant createdAt = sut.findById(exchangeRate.getId()).orElseThrow().getCreatedAt();

        // nothing created before this threshold - must not delete the rate
        sut.deleteByCreatedAtBefore(createdAt.minusSeconds(60));
        assertThat(sut.existsById(exchangeRate.getId()), is(true));

        int deleted = sut.deleteByCreatedAtBefore(createdAt.plusSeconds(60));
        assertThat(deleted >= 1, is(true));
        assertThat(sut.existsById(exchangeRate.getId()), is(false));
    }

    private static ExchangeRate newExchangeRate() {
        return new ExchangeRate("test", RateType.DEFERRED, Currencies.BTC, Currencies.EUR,
                DefaultNumberValue.of(new BigDecimal("42000.42")));
    }
}
