package org.tbk.xchange.jsr354;

import com.google.common.cache.LoadingCache;
import com.google.common.util.concurrent.UncheckedExecutionException;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.javamoney.moneta.spi.AbstractRateProvider;
import org.javamoney.moneta.spi.LazyBoundCurrencyConversion;
import org.tbk.xchange.jsr354.cache.ExchangeRateAvailabilityCache;
import org.tbk.xchange.jsr354.cache.ExchangeRateCache;

import javax.money.convert.*;

import static java.util.Objects.requireNonNull;

@Slf4j
public class CachingExchangeRateProvider extends AbstractRateProvider {

    private final ExchangeRateAvailabilityCache availabilityCache;

    private final ExchangeRateCache exchangeRateCache;

    public CachingExchangeRateProvider(ProviderContext providerContext,
                                       ExchangeRateAvailabilityCache availabilityCache,
                                       ExchangeRateCache exchangeRateCache) {
        super(ProviderContextBuilder.create(providerContext)
                .setRateTypes(RateType.DEFERRED)
                .build());

        this.availabilityCache = requireNonNull(availabilityCache);
        this.exchangeRateCache = requireNonNull(exchangeRateCache);
    }

    @Override
    public boolean isAvailable(@NonNull ConversionQuery conversionQuery) {
        boolean realtimeExplicitlyDemanded = isRealtimeExplicitlyDemanded(conversionQuery);

        if (realtimeExplicitlyDemanded) {
            availabilityCache.refresh(conversionQuery);
        }

        return getUnchecked(availabilityCache, conversionQuery);
    }

    @Override
    public ExchangeRate getExchangeRate(ConversionQuery conversionQuery) {
        boolean realtimeExplicitlyDemanded = isRealtimeExplicitlyDemanded(conversionQuery);

        if (realtimeExplicitlyDemanded) {
            exchangeRateCache.refresh(conversionQuery);
        }

        return getUnchecked(exchangeRateCache, conversionQuery);
    }

    /**
     * Loads the value and rethrows exceptions of the delegate (e.g. {@link CurrencyConversionException})
     * instead of wrapping them in guava's {@link UncheckedExecutionException}.
     */
    private static <V> V getUnchecked(LoadingCache<ConversionQuery, V> cache, ConversionQuery conversionQuery) {
        try {
            return cache.getUnchecked(conversionQuery);
        } catch (UncheckedExecutionException e) {
            if (e.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw e;
        }
    }

    private boolean isRealtimeExplicitlyDemanded(ConversionQuery conversionQuery) {
        return conversionQuery.getRateTypes().size() == 1
                && conversionQuery.getRateTypes().contains(RateType.REALTIME);
    }

    @Override
    public CurrencyConversion getCurrencyConversion(ConversionQuery conversionQuery) {
        // this provider only serves deferred rates - see constructor
        ConversionContext conversionContext = ConversionContextBuilder.create(this.getContext(), RateType.DEFERRED).build();
        return new LazyBoundCurrencyConversion(conversionQuery, this, conversionContext);
    }
}
