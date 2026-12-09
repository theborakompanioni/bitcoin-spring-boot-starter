package org.tbk.bitcoin.exchange;

import lombok.extern.slf4j.Slf4j;
import org.javamoney.moneta.convert.ExchangeRateBuilder;
import org.javamoney.moneta.spi.AbstractRateProvider;

import javax.money.CurrencyUnit;
import javax.money.convert.*;
import java.util.Optional;

@Slf4j
abstract class AbstractStandardExchangeRateProvider extends AbstractRateProvider {

    protected AbstractStandardExchangeRateProvider(ProviderContext providerContext) {
        super(providerContext);
    }

    /**
     * Returns currency the provider should use as base currency.
     *
     * @return the standard currency the provider should use as base currency.
     */
    protected abstract CurrencyUnit getStandardCurrencyUnit();

    @Override
    public boolean isAvailable(ConversionQuery conversionQuery) {
        if (isDirectStdQuery(conversionQuery)) {
            return false;
        }

        // we need both rates to support the conversion
        return isStdRateAvailable(conversionQuery, conversionQuery.getBaseCurrency())
                && isStdRateAvailable(conversionQuery, conversionQuery.getCurrency());
    }

    @Override
    public ExchangeRate getExchangeRate(ConversionQuery conversionQuery) {
        if (isDirectStdQuery(conversionQuery)) {
            return null;
        }

        CurrencyUnit baseCurrencyUnit = conversionQuery.getBaseCurrency();
        CurrencyUnit targetCurrencyUnit = conversionQuery.getCurrency();

        ExchangeRate stdToBaseExchangeRate = findStdRate(conversionQuery, baseCurrencyUnit).orElse(null);
        if (stdToBaseExchangeRate == null) {
            return null;
        }

        ExchangeRate stdToTargetExchangeRate = findStdRate(conversionQuery, targetCurrencyUnit).orElse(null);
        if (stdToTargetExchangeRate == null) {
            return null;
        }

        RateType stdToBaseRateType = stdToBaseExchangeRate.getContext().getRateType();
        RateType stdToTargetRateType = stdToTargetExchangeRate.getContext().getRateType();

        RateType combinedRateType = combineRateType(stdToBaseRateType, stdToTargetRateType);

        ConversionContext conversionContext = ConversionContext.from(this.getContext(), combinedRateType);

        return new ExchangeRateBuilder(conversionContext)
                .setBase(baseCurrencyUnit)
                .setTerm(targetCurrencyUnit)
                .setFactor(divide(stdToTargetExchangeRate.getFactor(), stdToBaseExchangeRate.getFactor()))
                .setRateChain(stdToBaseExchangeRate, stdToTargetExchangeRate)
                .build();
    }

    /**
     * Do not handle XXX -> STD or STD -> XXX conversions! A downstream provider should take care of these.
     */
    private boolean isDirectStdQuery(ConversionQuery conversionQuery) {
        CurrencyUnit standardCurrencyUnit = getStandardCurrencyUnit();
        return standardCurrencyUnit.equals(conversionQuery.getBaseCurrency())
                || standardCurrencyUnit.equals(conversionQuery.getCurrency());
    }

    private ConversionQuery stdQuery(ConversionQuery conversionQuery, CurrencyUnit termCurrencyUnit) {
        return conversionQuery.toBuilder()
                .setBaseCurrency(getStandardCurrencyUnit())
                .setTermCurrency(termCurrencyUnit)
                .build();
    }

    private boolean isStdRateAvailable(ConversionQuery conversionQuery, CurrencyUnit termCurrencyUnit) {
        ConversionQuery stdQuery = stdQuery(conversionQuery, termCurrencyUnit);
        return Optional.ofNullable(MonetaryConversions.getExchangeRateProvider(stdQuery))
                .map(it -> it.isAvailable(stdQuery))
                .orElse(false);
    }

    private Optional<ExchangeRate> findStdRate(ConversionQuery conversionQuery, CurrencyUnit termCurrencyUnit) {
        ConversionQuery stdQuery = stdQuery(conversionQuery, termCurrencyUnit);
        return Optional.ofNullable(MonetaryConversions.getExchangeRateProvider(stdQuery))
                .filter(it -> it.isAvailable(stdQuery))
                .map(it -> it.getExchangeRate(stdQuery));
    }

    private RateType combineRateType(RateType r1, RateType r2) {
        if (r1.equals(r2)) {
            return r1;
        }

        // handle REALTIME
        if (RateType.REALTIME.equals(r1)) {
            return r2;
        }
        if (RateType.REALTIME.equals(r2)) {
            return r1;
        }

        // handle DEFERRED
        if (RateType.DEFERRED.equals(r1)) {
            return r2;
        }
        if (RateType.DEFERRED.equals(r2)) {
            return r1;
        }

        // handle HISTORIC
        if (RateType.HISTORIC.equals(r1)) {
            return r2;
        }
        if (RateType.HISTORIC.equals(r2)) {
            return r1;
        }

        return RateType.OTHER;
    }
}
