package org.tbk.bitcoin.exchange;

import org.junit.jupiter.api.Test;

import javax.money.convert.ConversionQuery;
import javax.money.convert.ConversionQueryBuilder;
import javax.money.convert.ExchangeRate;
import javax.money.convert.RateType;
import java.math.BigDecimal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

class BitcoinStandardExchangeRateProviderTest {

    private final BitcoinStandardExchangeRateProvider sut = new BitcoinStandardExchangeRateProvider();

    private static ConversionQuery query(String base, String term) {
        return ConversionQueryBuilder.of()
                .setBaseCurrency(base)
                .setTermCurrency(term)
                // the provider resolves the BTC legs with the providers of the given query
                .setProviderName(FixedBitcoinRateProvider.PROVIDER_NAME)
                .build();
    }

    @Test
    void itShouldCalculateRateViaBitcoin() {
        ConversionQuery eurToUsd = query("EUR", "USD");

        assertThat(sut.isAvailable(eurToUsd), is(true));

        ExchangeRate exchangeRate = sut.getExchangeRate(eurToUsd);
        assertThat(exchangeRate, is(notNullValue()));
        assertThat(exchangeRate.getBaseCurrency().getCurrencyCode(), is("EUR"));
        assertThat(exchangeRate.getCurrency().getCurrencyCode(), is("USD"));
        assertThat(exchangeRate.getFactor().numberValue(BigDecimal.class), is(closeTo(new BigDecimal("1.2"), BigDecimal.ZERO)));
        assertThat(exchangeRate.getExchangeRateChain(), hasSize(2));
        assertThat(exchangeRate.getContext().getProviderName(), is("BITCOIN-STANDARD"));
    }

    @Test
    void itShouldCombineRateTypesOfBothLegs() {
        // BTC -> EUR is deferred, BTC -> USD is historic: the combined rate is historic
        assertThat(sut.getExchangeRate(query("EUR", "USD")).getContext().getRateType(), is(RateType.HISTORIC));
        assertThat(sut.getExchangeRate(query("USD", "EUR")).getContext().getRateType(), is(RateType.HISTORIC));
    }

    @Test
    void itShouldNotHandleDirectBitcoinQueries() {
        assertThat(sut.isAvailable(query("BTC", "EUR")), is(false));
        assertThat(sut.getExchangeRate(query("BTC", "EUR")), is(nullValue()));
        assertThat(sut.isAvailable(query("EUR", "BTC")), is(false));
        assertThat(sut.getExchangeRate(query("EUR", "BTC")), is(nullValue()));
    }

    @Test
    void itShouldNotBeAvailableIfOneLegIsMissing() {
        assertThat(sut.isAvailable(query("EUR", "JPY")), is(false));
        assertThat(sut.getExchangeRate(query("EUR", "JPY")), is(nullValue()));
    }
}
