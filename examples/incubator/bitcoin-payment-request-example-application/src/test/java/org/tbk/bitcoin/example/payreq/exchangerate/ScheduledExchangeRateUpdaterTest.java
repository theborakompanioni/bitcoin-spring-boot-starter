package org.tbk.bitcoin.example.payreq.exchangerate;

import org.javamoney.moneta.convert.ExchangeRateBuilder;
import org.javamoney.moneta.spi.DefaultNumberValue;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.tbk.bitcoin.example.payreq.common.Currencies;

import javax.money.convert.ConversionContext;
import javax.money.convert.ConversionQuery;
import javax.money.convert.ExchangeRateProvider;
import javax.money.convert.ProviderContext;
import javax.money.convert.RateType;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ScheduledExchangeRateUpdaterTest {

    private static ExchangeRateProvider provider(String name) {
        ExchangeRateProvider provider = mock(ExchangeRateProvider.class);
        when(provider.getContext()).thenReturn(ProviderContext.of(name));
        return provider;
    }

    @Test
    void itShouldLoadExchangeRatesOfRemainingProvidersIfOneFails() {
        ExchangeRateProvider failing = provider("FAILING");
        when(failing.isAvailable(any(ConversionQuery.class))).thenReturn(true);
        when(failing.getExchangeRate(any(ConversionQuery.class))).thenThrow(new IllegalStateException("rate limited"));

        ExchangeRateProvider working = provider("WORKING");
        when(working.isAvailable(any(ConversionQuery.class))).thenReturn(true);
        when(working.getExchangeRate(any(ConversionQuery.class))).thenAnswer(invocation -> {
            ConversionQuery query = invocation.getArgument(0);
            return new ExchangeRateBuilder(ConversionContext.of("WORKING", RateType.DEFERRED))
                    .setBase(query.getBaseCurrency())
                    .setTerm(query.getCurrency())
                    .setFactor(DefaultNumberValue.of(BigDecimal.TEN))
                    .build();
        });

        Map<String, ExchangeRateProvider> providers = new LinkedHashMap<>();
        providers.put("failing", failing);
        providers.put("working", working);

        ApplicationContext applicationContext = mock(ApplicationContext.class);
        when(applicationContext.getBeansOfType(ExchangeRateProvider.class)).thenReturn(providers);

        ExchangeRates exchangeRates = mock(ExchangeRates.class);
        ScheduledExchangeRateUpdater sut = new ScheduledExchangeRateUpdater(exchangeRates,
                new TransactionTemplate(mock(PlatformTransactionManager.class)));
        sut.setApplicationContext(applicationContext);

        sut.fetchExchangeRatesOneIteration();

        // one rate for every fiat currency (EUR and USD) of the working provider
        verify(exchangeRates, times(2)).save(any(ExchangeRate.class));
        verify(working).getExchangeRate(argThat((ConversionQuery it) -> it.getCurrency().equals(Currencies.EUR)));
        verify(working).getExchangeRate(argThat((ConversionQuery it) -> it.getCurrency().equals(Currencies.USD)));
    }
}
