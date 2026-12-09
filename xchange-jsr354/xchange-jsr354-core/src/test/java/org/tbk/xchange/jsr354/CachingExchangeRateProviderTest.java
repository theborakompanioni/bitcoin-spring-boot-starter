package org.tbk.xchange.jsr354;

import com.google.common.cache.CacheBuilderSpec;
import org.javamoney.moneta.convert.ExchangeRateBuilder;
import org.javamoney.moneta.spi.DefaultNumberValue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tbk.xchange.jsr354.cache.ConversionQueryCache;
import org.tbk.xchange.jsr354.cache.ExchangeRateAvailabilityCache;
import org.tbk.xchange.jsr354.cache.ExchangeRateCache;

import javax.money.convert.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CachingExchangeRateProviderTest {

    private static final CacheBuilderSpec CACHE_SPEC = CacheBuilderSpec.parse("maximumSize=100,expireAfterWrite=1h");

    private static final ConversionQuery QUERY_WITHOUT_RATE_TYPE = ConversionQueryBuilder.of()
            .setBaseCurrency("BTC")
            .setTermCurrency("USD")
            .build();

    private static final ConversionQuery REALTIME_QUERY = ConversionQueryBuilder.of()
            .setBaseCurrency("BTC")
            .setTermCurrency("USD")
            .setRateTypes(RateType.REALTIME)
            .build();

    private ExchangeRateProvider delegate;

    private CachingExchangeRateProvider sut;

    @BeforeEach
    void setUp() {
        ProviderContext providerContext = ProviderContextBuilder.of("test", RateType.REALTIME).build();

        delegate = mock(ExchangeRateProvider.class);
        when(delegate.getContext()).thenReturn(providerContext);
        when(delegate.isAvailable(any(ConversionQuery.class))).thenReturn(true);
        when(delegate.getExchangeRate(any(ConversionQuery.class))).thenAnswer(invocation -> exchangeRate(providerContext));

        sut = new CachingExchangeRateProvider(providerContext,
                new ExchangeRateAvailabilityCache(ConversionQueryCache.builder(CACHE_SPEC, delegate)),
                new ExchangeRateCache(ConversionQueryCache.builder(CACHE_SPEC, delegate)));
    }

    @Test
    void itShouldOnlyProvideDeferredRates() {
        assertThat(sut.getContext().getRateTypes().size(), is(1));
        assertThat(sut.getContext().getRateTypes().contains(RateType.DEFERRED), is(true));
    }

    @Test
    void itShouldServeExchangeRateFromCache() {
        ExchangeRate first = sut.getExchangeRate(QUERY_WITHOUT_RATE_TYPE);
        ExchangeRate second = sut.getExchangeRate(QUERY_WITHOUT_RATE_TYPE);

        assertThat(second, is(sameInstance(first)));
        verify(delegate, times(1)).getExchangeRate(any(ConversionQuery.class));
    }

    @Test
    void itShouldRefreshExchangeRateIfRealtimeIsExplicitlyDemanded() {
        List<ExchangeRate> loaded = new ArrayList<>();
        when(delegate.getExchangeRate(any(ConversionQuery.class))).thenAnswer(invocation -> {
            ExchangeRate rate = exchangeRate(delegate.getContext());
            loaded.add(rate);
            return rate;
        });

        ExchangeRate first = sut.getExchangeRate(REALTIME_QUERY);
        ExchangeRate second = sut.getExchangeRate(REALTIME_QUERY);

        // every realtime query returns the freshly loaded value - never a previously cached one
        assertThat(loaded.size(), is(2));
        assertThat(first, is(sameInstance(loaded.get(0))));
        assertThat(second, is(sameInstance(loaded.get(1))));
    }

    @Test
    void itShouldServeAvailabilityFromCache() {
        assertThat(sut.isAvailable(QUERY_WITHOUT_RATE_TYPE), is(true));
        assertThat(sut.isAvailable(QUERY_WITHOUT_RATE_TYPE), is(true));

        verify(delegate, times(1)).isAvailable(any(ConversionQuery.class));
    }

    @Test
    void itShouldRefreshAvailabilityIfRealtimeIsExplicitlyDemanded() {
        sut.isAvailable(REALTIME_QUERY);
        sut.isAvailable(REALTIME_QUERY);

        verify(delegate, times(2)).isAvailable(any(ConversionQuery.class));
    }

    @Test
    void itShouldRethrowExceptionsOfDelegate() {
        CurrencyConversionException error = new CurrencyConversionException(
                javax.money.Monetary.getCurrency("BTC"), javax.money.Monetary.getCurrency("USD"), null);
        when(delegate.getExchangeRate(any(ConversionQuery.class))).thenThrow(error);
        when(delegate.isAvailable(any(ConversionQuery.class))).thenThrow(new IllegalStateException("simulated"));

        // must not be wrapped in guava's `UncheckedExecutionException`
        CurrencyConversionException e = assertThrows(CurrencyConversionException.class,
                () -> sut.getExchangeRate(QUERY_WITHOUT_RATE_TYPE));
        assertThat(e, is(sameInstance(error)));

        assertThrows(IllegalStateException.class, () -> sut.isAvailable(QUERY_WITHOUT_RATE_TYPE));
    }

    @Test
    void itShouldRejectCacheSpecWithoutExpiration() {
        CacheBuilderSpec specWithoutExpiration = CacheBuilderSpec.parse("maximumSize=100");

        assertThrows(IllegalArgumentException.class, () -> ConversionQueryCache.builder(specWithoutExpiration, delegate));
    }

    private static ExchangeRate exchangeRate(ProviderContext providerContext) {
        return new ExchangeRateBuilder(ConversionContext.of(providerContext.getProviderName(), RateType.REALTIME))
                .setBase(javax.money.Monetary.getCurrency("BTC"))
                .setTerm(javax.money.Monetary.getCurrency("USD"))
                .setFactor(DefaultNumberValue.of(new BigDecimal("42000")))
                .build();
    }
}
