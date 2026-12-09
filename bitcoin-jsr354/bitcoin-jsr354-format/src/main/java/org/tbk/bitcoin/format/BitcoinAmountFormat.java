package org.tbk.bitcoin.format;

import javax.money.CurrencyUnit;
import javax.money.Monetary;
import javax.money.MonetaryAmount;
import javax.money.MonetaryAmountFactory;
import javax.money.format.AmountFormatContext;
import javax.money.format.MonetaryAmountFormat;
import javax.money.format.MonetaryParseException;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.ParseException;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class BitcoinAmountFormat implements MonetaryAmountFormat {
    private static final String NBSP = "\u00A0"; // No-Break Space
    private static final String NNBSP = "\u202F"; // Narrow No-Break Space
    private static final String SEPARATOR = NBSP;
    private static final int BITCOIN_FRACTION_DIGITS = 8;
    private final AmountFormatContext context;

    BitcoinAmountFormat(AmountFormatContext context) {
        this.context = context;
    }

    @Override
    public AmountFormatContext getContext() {
        return context;
    }

    @Override
    public void print(Appendable appendable, MonetaryAmount amount) throws IOException {
        appendable.append(queryFrom(amount));
    }

    @Override
    public MonetaryAmount parse(CharSequence text) throws MonetaryParseException {
        String[] array = text.toString().split(" " + "|" + NBSP + "|" + NNBSP);

        if (array.length < 2) {
            String errorMessage = String.format("An error happened when try to parse the Monetary Amount. "
                    + "Expected length of greater than or equal to 2 after split, but got: %d", array.length);
            throw new MonetaryParseException(errorMessage, text, 0);
        }

        CurrencyUnit currencyUnit = Monetary.getCurrency(array[0]);

        DecimalFormat df = createDecimalFormat(fractionDigits(currencyUnit));
        df.setParseBigDecimal(true);

        String sanitizedNumberValue = Stream.of(array).skip(1)
                .collect(Collectors.joining())
                .replaceAll(NNBSP, "")
                .replaceAll(NBSP, "")
                .replaceAll(" ", "");
        try {
            return context.get(MonetaryAmountFactory.class)
                    .setCurrency(currencyUnit)
                    .setNumber(df.parse(sanitizedNumberValue))
                    .create();
        } catch (ParseException e) {
            throw new MonetaryParseException(e.getMessage(), e.getErrorOffset());
        }
    }

    @Override
    public String queryFrom(MonetaryAmount amount) {
        int fractionDigits = fractionDigits(amount.getCurrency());
        DecimalFormat df = createDecimalFormat(fractionDigits);

        BigDecimal number = amount.getNumber().numberValue(BigDecimal.class)
                .setScale(fractionDigits, RoundingMode.HALF_UP);

        String numberFormatted = df.format(number);

        // group the 8 fraction digits like "0.00 000 001" - only applicable to currencies with 8 fraction digits
        String withSpaces = fractionDigits != BITCOIN_FRACTION_DIGITS ? numberFormatted : new StringBuilder(numberFormatted)
                .insert(numberFormatted.indexOf('.') + 3, NNBSP)
                .insert(numberFormatted.indexOf('.') + 7, NNBSP)
                .toString();

        return amount.getCurrency().getCurrencyCode() + SEPARATOR + withSpaces;
    }

    /**
     * Currencies without a meaningful minor unit (e.g. XAU or XDR) report -1 - treat them as having no fraction digits.
     */
    private static int fractionDigits(CurrencyUnit currencyUnit) {
        return Math.max(0, currencyUnit.getDefaultFractionDigits());
    }

    private static DecimalFormat createDecimalFormat(int fractionDigits) {
        // must not depend on the default locale, e.g. "," is the decimal separator in german locale
        DecimalFormat df = new DecimalFormat("#,###.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        df.setMinimumFractionDigits(fractionDigits);
        df.setMaximumFractionDigits(fractionDigits);
        return df;
    }
}
