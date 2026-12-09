package org.tbk.bitcoin.example.payreq.exchangerate;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jmolecules.ddd.annotation.Service;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.tbk.bitcoin.example.payreq.common.Currencies;

import javax.money.CurrencyUnit;
import javax.money.NumberValue;
import javax.money.convert.ConversionQuery;
import javax.money.convert.ConversionQueryBuilder;
import javax.money.convert.ExchangeRateProvider;
import javax.money.convert.RateType;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
@RequiredArgsConstructor
class ScheduledExchangeRateUpdater implements ApplicationContextAware, DisposableBean {

    /**
     * How long fetched exchange rates are kept. Rates are fetched every 2 minutes for every
     * provider and currency pair - without a retention, the table would grow by thousands of rows a day.
     */
    static final Duration RETENTION = Duration.ofDays(7);

    @NonNull
    private final ExchangeRates exchangeRates;

    @NonNull
    private final TransactionTemplate transactionTemplate;

    private final AtomicReference<ApplicationContext> applicationContext = new AtomicReference<>();

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext.set(applicationContext);
    }

    @Override
    public void destroy() {
        // reset application context - avoid accessing beans during shutdown phase
        this.applicationContext.set(null);
    }

    @Scheduled(initialDelay = 0, fixedDelay = 120_000)
    public void fetchExchangeRatesOneIteration() {
        fetchExchangeRates();
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 3_600_000)
    public void deleteExpiredExchangeRates() {
        Instant threshold = Instant.now().minus(RETENTION);
        int deleted = exchangeRates.deleteByCreatedAtBefore(threshold);
        log.debug("Deleted {} exchange rates created before {}", deleted, threshold);
    }

    private void fetchExchangeRates() {
        Collection<ExchangeRateProvider> exchangeRateProviders = exchangeRateProviders();
        if (exchangeRateProviders.isEmpty()) {
            log.warn("No ExchangeRateProvider found.");
            return;
        }

        log.debug("======================================================");
        log.debug("Available provider count: {}", exchangeRateProviders.size());

        List<CurrencyUnit> fiatCurrencyUnits = List.of(Currencies.EUR, Currencies.USD);

        fiatCurrencyUnits.forEach(fiatCurrencyUnit -> {
            log.debug("trying to load exchange rate for {}/{}", fiatCurrencyUnit, Currencies.BTC);
            loadExchangeRate(exchangeRateProviders, Currencies.BTC, fiatCurrencyUnit);
        });
        log.debug("======================================================");
    }

    private Collection<ExchangeRateProvider> exchangeRateProviders() {
        return Optional.ofNullable(applicationContext.get())
                .map(it -> it.getBeansOfType(ExchangeRateProvider.class))
                .map(Map::values)
                .orElseGet(Collections::emptyList);
    }

    private ExchangeRate createEntity(javax.money.convert.ExchangeRate exchangeRate) {
        String providerName = exchangeRate.getContext().getProviderName();
        RateType rateType = exchangeRate.getContext().getRateType();
        NumberValue factor = exchangeRate.getFactor();
        ExchangeRate entity = new ExchangeRate(providerName, rateType, exchangeRate.getBaseCurrency(), exchangeRate.getCurrency(), factor);

        return entity;
    }

    private void loadExchangeRate(Collection<ExchangeRateProvider> exchangeRateProviders,
                                  CurrencyUnit base,
                                  CurrencyUnit term) {

        ConversionQueryBuilder conversionQueryBuilder = ConversionQueryBuilder.of()
                .setBaseCurrency(base)
                .setTermCurrency(term);

        ConversionQuery conversionQuery = conversionQueryBuilder.build();

        log.debug("------------------------------------------------------");
        log.debug("ConversionQuery: {}", conversionQuery);

        exchangeRateProviders.forEach(exchangeRateProvider -> {
            // a failing provider (e.g. outage or rate limit) must not prevent loading rates from the others
            try {
                if (exchangeRateProvider.isAvailable(conversionQuery)) {
                    loadExchangeRate(exchangeRateProvider, conversionQuery);
                }
            } catch (RuntimeException e) {
                log.warn("Could not load exchange rate from provider {}: {}",
                        exchangeRateProvider.getContext().getProviderName(), e.getMessage());
            }
        });
        log.debug("------------------------------------------------------");
    }

    private void loadExchangeRate(ExchangeRateProvider exchangeRateProvider,
                                  ConversionQuery conversionQuery) {
        log.debug("------------------------------------------------------");
        log.debug("Provider: {}", exchangeRateProvider.getContext());

        javax.money.convert.ExchangeRate exchangeRate = exchangeRateProvider.getExchangeRate(conversionQuery);

        transactionTemplate.executeWithoutResult(tx -> {
            ExchangeRate entity = createEntity(exchangeRate);
            exchangeRates.save(entity);
        });

        log.debug("exchangeRate: {}", exchangeRate);
    }
}
