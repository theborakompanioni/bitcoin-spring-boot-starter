package org.tbk.electrum.model;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.Optional;

@Value
@Builder
public class AddressWithBalance {
    public static AddressWithBalance from(List<String> values) {
        if (values.size() < 2) {
            throw new IllegalArgumentException("'values' must contain at least two entries");
        }
        return AddressWithBalance.builder()
                .address(values.get(0))
                .balance(TxoValue.ofBtc(values.get(1)))
                .label(values.size() < 3 ? null : toLabel(values.get(2)).orElse(null))
                .build();
    }

    /**
     * Electrum returns labels as python {@code repr()}, e.g. {@code 'label'} or {@code "it's"}.
     */
    static Optional<String> toLabel(@Nullable String value) {
        if (value == null) {
            return Optional.empty();
        }
        String label = unquotePythonRepr(value);
        return label.isEmpty() ? Optional.empty() : Optional.of(label);
    }

    private static String unquotePythonRepr(String value) {
        boolean quoted = value.length() >= 2
                         && (value.charAt(0) == '\'' || value.charAt(0) == '"')
                         && value.charAt(value.length() - 1) == value.charAt(0);
        if (!quoted) {
            return value;
        }

        String content = value.substring(1, value.length() - 1);
        StringBuilder sb = new StringBuilder(content.length());
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c != '\\' || i + 1 >= content.length()) {
                sb.append(c);
                continue;
            }
            char next = content.charAt(++i);
            switch (next) {
                case 'n' -> sb.append('\n');
                case 't' -> sb.append('\t');
                case 'r' -> sb.append('\r');
                case 'x' -> i = appendCodePoint(sb, content, i, 2);
                case 'u' -> i = appendCodePoint(sb, content, i, 4);
                case 'U' -> i = appendCodePoint(sb, content, i, 8);
                default -> sb.append(next);
            }
        }
        return sb.toString();
    }

    private static int appendCodePoint(StringBuilder sb, String content, int index, int digits) {
        int end = index + 1 + digits;
        if (end > content.length()) {
            sb.append(content, index - 1, content.length());
            return content.length() - 1;
        }
        sb.appendCodePoint(Integer.parseInt(content, index + 1, end, 16));
        return end - 1;
    }

    @NonNull
    String address;

    @NonNull
    TxoValue balance;

    String label;

    public Optional<String> getLabel() {
        return Optional.ofNullable(label);
    }
}
