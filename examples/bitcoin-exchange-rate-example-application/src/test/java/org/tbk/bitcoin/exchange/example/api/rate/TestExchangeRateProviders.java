package org.tbk.bitcoin.exchange.example.api.rate;

import org.javamoney.moneta.convert.ExchangeRateBuilder;
import org.javamoney.moneta.spi.AbstractRateProvider;
import org.javamoney.moneta.spi.DefaultNumberValue;

import javax.money.convert.ConversionContext;
import javax.money.convert.ConversionQuery;
import javax.money.convert.ExchangeRate;
import javax.money.convert.ProviderContext;
import javax.money.convert.ProviderContextBuilder;
import javax.money.convert.RateType;
import java.math.BigDecimal;

final class TestExchangeRateProviders {

    private TestExchangeRateProviders() {
        throw new UnsupportedOperationException();
    }

    /**
     * A provider that fails on every request, e.g. during an outage.
     */
    public static final class Failing extends AbstractRateProvider {
        // public: required by the ServiceLoader
        // CHECKSTYLE IGNORE RedundantModifier FOR NEXT 1 LINES
        public Failing() {
            super(ProviderContextBuilder.of("TEST-FAILING", RateType.DEFERRED).build());
        }

        @Override
        public boolean isAvailable(ConversionQuery conversionQuery) {
            throw new IllegalStateException("simulated outage");
        }

        @Override
        public ExchangeRate getExchangeRate(ConversionQuery conversionQuery) {
            throw new IllegalStateException("simulated outage");
        }
    }

    public static final class Working extends AbstractRateProvider {
        private static final ProviderContext CONTEXT = ProviderContextBuilder.of("TEST-WORKING", RateType.DEFERRED).build();

        // public: required by the ServiceLoader
        // CHECKSTYLE IGNORE RedundantModifier FOR NEXT 1 LINES
        public Working() {
            super(CONTEXT);
        }

        @Override
        public ExchangeRate getExchangeRate(ConversionQuery conversionQuery) {
            return new ExchangeRateBuilder(ConversionContext.of(CONTEXT.getProviderName(), RateType.DEFERRED))
                    .setBase(conversionQuery.getBaseCurrency())
                    .setTerm(conversionQuery.getCurrency())
                    .setFactor(DefaultNumberValue.of(BigDecimal.TEN))
                    .build();
        }
    }
}
