package org.tbk.bitcoin.exchange;

import org.javamoney.moneta.convert.ExchangeRateBuilder;
import org.javamoney.moneta.spi.AbstractRateProvider;
import org.javamoney.moneta.spi.DefaultNumberValue;

import javax.money.Monetary;
import javax.money.convert.ConversionContext;
import javax.money.convert.ConversionQuery;
import javax.money.convert.ExchangeRate;
import javax.money.convert.ProviderContextBuilder;
import javax.money.convert.RateType;
import java.math.BigDecimal;

/**
 * Test provider with fixed rates: BTC -> EUR (50,000; deferred) and BTC -> USD (60,000; historic).
 */
public class FixedBitcoinRateProvider extends AbstractRateProvider {
    static final String PROVIDER_NAME = "TEST-FIXED-BTC";

    public FixedBitcoinRateProvider() {
        super(ProviderContextBuilder.of(PROVIDER_NAME, RateType.DEFERRED, RateType.HISTORIC).build());
    }

    @Override
    public boolean isAvailable(ConversionQuery conversionQuery) {
        return getExchangeRate(conversionQuery) != null;
    }

    @Override
    public ExchangeRate getExchangeRate(ConversionQuery conversionQuery) {
        if (!"BTC".equals(conversionQuery.getBaseCurrency().getCurrencyCode())) {
            return null;
        }
        return switch (conversionQuery.getCurrency().getCurrencyCode()) {
            case "EUR" -> rate("EUR", "50000", RateType.DEFERRED);
            case "USD" -> rate("USD", "60000", RateType.HISTORIC);
            default -> null;
        };
    }

    private ExchangeRate rate(String term, String factor, RateType rateType) {
        return new ExchangeRateBuilder(ConversionContext.of(PROVIDER_NAME, rateType))
                .setBase(Monetary.getCurrency("BTC"))
                .setTerm(Monetary.getCurrency(term))
                .setFactor(DefaultNumberValue.of(new BigDecimal(factor)))
                .build();
    }
}
