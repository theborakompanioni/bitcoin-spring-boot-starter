package org.tbk.bitcoin.exchange.example.api.rate;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import javax.money.Monetary;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

class ExchangeRateCtrlTest {

    private final ExchangeRateCtrl sut = new ExchangeRateCtrl();

    @Test
    void itShouldReturnRatesOfRemainingProvidersIfOneFails() {
        ResponseEntity<ExchangeRateResponseDto> response = sut.latest(Monetary.getCurrency("EUR"),
                List.of(Monetary.getCurrency("USD")),
                List.of("TEST-FAILING", "TEST-WORKING"));

        assertThat(response.getStatusCode().is2xxSuccessful(), is(true));
        assertThat(response.getBody().getRates(), hasSize(1));
    }
}
