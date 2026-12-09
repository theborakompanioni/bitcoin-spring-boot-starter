package org.tbk.bitcoin.autodca.example.command;

import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.javamoney.moneta.Money;
import org.knowm.xchange.currency.Currency;
import org.knowm.xchange.currency.CurrencyPair;
import org.knowm.xchange.dto.marketdata.Ticker;
import org.knowm.xchange.kraken.KrakenExchange;
import org.knowm.xchange.kraken.service.KrakenAccountService;
import org.knowm.xchange.kraken.service.KrakenMarketDataService;
import org.springframework.boot.ApplicationArguments;
import org.tbk.bitcoin.autodca.example.BitcoinAutoDcaExampleApplicationConfig.DryRunOption;
import org.tbk.bitcoin.autodca.example.BitcoinAutoDcaExampleProperties;
import org.tbk.bitcoin.format.BitcoinAmountFormatProvider;

import javax.money.CurrencyUnit;
import javax.money.Monetary;
import javax.money.MonetaryAmount;
import javax.money.format.MonetaryAmountFormat;
import javax.money.format.MonetaryFormats;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static java.util.Objects.requireNonNull;

@Slf4j
public class KrakenRebalanceCommandRunner extends ConditionalOnNonOptionApplicationRunner {

    private static final CurrencyUnit bitcoinCurrencyUnit = Monetary.getCurrency("BTC");
    private static final MonetaryAmountFormat moneyFormat = MonetaryFormats
            .getAmountFormat(BitcoinAmountFormatProvider.formatNameBitcoin());

    private static final BigDecimal defaultBitcoinTargetPercentage = new BigDecimal("0.5"); // 0.5 := 50%

    private final KrakenExchange exchange;
    private final BitcoinAutoDcaExampleProperties properties;
    private final DryRunOption dryRun;

    public KrakenRebalanceCommandRunner(KrakenExchange exchange,
                                        BitcoinAutoDcaExampleProperties properties,
                                        DryRunOption dryRun) {
        super("rebalance");
        this.exchange = requireNonNull(exchange);
        this.properties = requireNonNull(properties);
        this.dryRun = requireNonNull(dryRun);
    }

    @Override
    @SneakyThrows({IllegalStateException.class, IOException.class})
    protected void doRun(ApplicationArguments args) {
        log.debug("Calculate rebalance on exchange {}", exchange);

        if (!dryRun.isEnabled()) {
            throw new IllegalStateException("Currently only implemented with '--dry-run' option");
        }

        BigDecimal bitcoinTargetPercentage = Optional.ofNullable(args.getOptionValues("target"))
                .flatMap(it -> it.stream().findFirst())
                .map(BigDecimal::new)
                .orElse(defaultBitcoinTargetPercentage);
        // target percentage must be between 0 and 1
        boolean targetParamIsWithinBounds = bitcoinTargetPercentage.compareTo(BigDecimal.ZERO) >= 0
                && bitcoinTargetPercentage.compareTo(BigDecimal.ONE) <= 0;

        if (!targetParamIsWithinBounds) {
            throw new IllegalStateException("Invalid target percentage param: " + bitcoinTargetPercentage);
        }

        Currency bitcoin = Currency.BTC;
        Currency fiatCurrency = Currency.getInstance(properties.getFiatCurrency());

        CurrencyPair currencyPair = new CurrencyPair(bitcoin, fiatCurrency);
        boolean supportedCurrencyPair = exchange.getExchangeInstruments().contains(currencyPair);
        if (!supportedCurrencyPair) {
            throw new IllegalStateException("Currency pair is not supported: " + currencyPair);
        }

        // ---------------------------------------------- balance
        KrakenAccountService accountService = (KrakenAccountService) exchange.getAccountService();
        Map<String, BigDecimal> krakenBalance = accountService.getKrakenBalance();

        Map<String, BigDecimal> krakenPositiveBalances = krakenBalance.entrySet().stream()
                .filter(it -> it.getValue().compareTo(BigDecimal.ZERO) > 0)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        if (krakenPositiveBalances.isEmpty()) {
            System.out.println("❌ There is no currency pair with a positive balance.");
            return;
        }

        BigDecimal bitcoinBalanceValue = bitcoin.getCurrencyCodes().stream()
                .filter(it -> krakenBalance.containsKey("X" + it))
                .map(it -> krakenBalance.get("X" + it))
                .findFirst()
                .or(() -> Optional.ofNullable(krakenBalance.get(bitcoin.getCurrencyCode())))
                .orElse(BigDecimal.ZERO);
        Money bitcoinBalance = Money.of(bitcoinBalanceValue, bitcoinCurrencyUnit);

        BigDecimal fiatBalanceValue = Optional.ofNullable(krakenBalance.get("Z" + fiatCurrency.getCurrencyCode()))
                .or(() -> Optional.ofNullable(krakenBalance.get(fiatCurrency.getCurrencyCode())))
                .orElse(BigDecimal.ZERO);
        Money fiatBalance = Money.of(fiatBalanceValue, fiatCurrency.getCurrencyCode());
        // ---------------------------------------------- balance - end

        // ---------------------------------------------- ask/bid
        KrakenMarketDataService marketDataService = (KrakenMarketDataService) exchange.getMarketDataService();
        Ticker ticker = marketDataService.getTicker(currencyPair);
        // ---------------------------------------------- ask/bid - end

        Money oneBitcoin = Money.of(BigDecimal.ONE, "BTC");
        Money oneBitcoinInFiat = Money.of(ticker.getAsk(), fiatCurrency.getCurrencyCode());
        System.out.printf("📎 %s = %s%n",
                moneyFormat.format(oneBitcoin),
                moneyFormat.format(oneBitcoinInFiat));

        Money bitcoinInFiat = oneBitcoinInFiat.multiply(bitcoinBalance.getNumber());
        Money totalInFiat = fiatBalance.add(bitcoinInFiat);
        Money fiatInBitcoin = Money.of(fiatBalance.divide(oneBitcoinInFiat.getNumber()).getNumber(), bitcoinCurrencyUnit);
        Money totalInBitcoin = bitcoinBalance.add(fiatInBitcoin);

        BigDecimal percentageOfBalanceInBtc = percentage(bitcoinBalance.getNumberStripped(), totalInBitcoin.getNumberStripped());

        System.out.printf("💰 Balance BTC (%s%%): %s (%s)%n",
                percentageOfBalanceInBtc,
                moneyFormat.format(bitcoinBalance),
                moneyFormat.format(bitcoinInFiat));

        BigDecimal percentageOfBalanceInFiat = percentage(fiatInBitcoin.getNumberStripped(), totalInBitcoin.getNumberStripped());
        System.out.printf("💰 Balance FIAT (%s%%): %s (%s)%n",
                percentageOfBalanceInFiat,
                moneyFormat.format(fiatBalance),
                moneyFormat.format(fiatInBitcoin));

        System.out.printf("   (_Hypothetical_ Total Balances: %s or %s)%n",
                moneyFormat.format(totalInBitcoin),
                moneyFormat.format(totalInFiat));

        Money bitcoinTargetBalance = totalInBitcoin.multiply(bitcoinTargetPercentage);

        System.out.printf("📎 Target Balance BTC (%s%%): %s%n",
                bitcoinTargetPercentage.multiply(BigDecimal.valueOf(100)),
                moneyFormat.format(bitcoinTargetBalance));

        Money missingBitcoin = bitcoinTargetBalance.subtract(bitcoinBalance);
        Money missingBitcoinInFiat = oneBitcoinInFiat.multiply(missingBitcoin.getNumber());

        MonetaryAmount source = missingBitcoinInFiat;
        MonetaryAmount target = missingBitcoin;

        boolean buyBitcoin = missingBitcoin.isPositive();
        if (!buyBitcoin) {
            MonetaryAmount tmp = source.abs();
            source = target.abs();
            target = tmp;
        }

        System.out.printf("📈 You should use %s to get %s%n",
                moneyFormat.format(source),
                moneyFormat.format(target));
    }

    /**
     * Returns the percentage of {@code part} in {@code total} with 2 decimals, e.g. 1 of 3 is 33.33.
     */
    static BigDecimal percentage(BigDecimal part, BigDecimal total) {
        if (total.signum() == 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        // the scale must be given explicitly - otherwise the scale of 'part' is used (e.g. 1/3 would be 0)
        return part.divide(total, 4, RoundingMode.HALF_UP).movePointRight(2);
    }
}
