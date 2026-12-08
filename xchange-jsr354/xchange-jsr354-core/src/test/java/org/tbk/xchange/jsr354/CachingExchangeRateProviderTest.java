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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CachingExchangeRateProviderTest {

    private static final CacheBuilderSpec CACHE_SPEC = CacheBuilderSpec.parse("maximumSize=100,expireAfterWrite=1h");

    private static final ConversionQuery DEFERRED_QUERY = ConversionQueryBuilder.of()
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
        ExchangeRate first = sut.getExchangeRate(DEFERRED_QUERY);
        ExchangeRate second = sut.getExchangeRate(DEFERRED_QUERY);

        assertThat(second, is(first));
        verify(delegate, times(1)).getExchangeRate(any(ConversionQuery.class));
    }

    @Test
    void itShouldRefreshExchangeRateIfRealtimeIsExplicitlyDemanded() {
        sut.getExchangeRate(REALTIME_QUERY);
        sut.getExchangeRate(REALTIME_QUERY);

        verify(delegate, times(2)).getExchangeRate(any(ConversionQuery.class));
    }

    @Test
    void itShouldServeAvailabilityFromCache() {
        assertThat(sut.isAvailable(DEFERRED_QUERY), is(true));
        assertThat(sut.isAvailable(DEFERRED_QUERY), is(true));

        verify(delegate, times(1)).isAvailable(any(ConversionQuery.class));
    }

    @Test
    void itShouldRefreshAvailabilityIfRealtimeIsExplicitlyDemanded() {
        sut.isAvailable(REALTIME_QUERY);
        sut.isAvailable(REALTIME_QUERY);

        verify(delegate, times(2)).isAvailable(any(ConversionQuery.class));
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
