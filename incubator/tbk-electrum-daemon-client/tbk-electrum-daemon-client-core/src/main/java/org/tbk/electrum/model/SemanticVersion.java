package org.tbk.electrum.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Value;

import org.jspecify.annotations.Nullable;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Objects.requireNonNull;

@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SemanticVersion {
    private static final Pattern PATTERN = Pattern.compile("^(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?.*$");

    public static Optional<SemanticVersion> tryParse(String version) {
        Matcher matcher = PATTERN.matcher(requireNonNull(version));
        if (!matcher.matches()) {
            return Optional.empty();
        }

        return Optional.of(new SemanticVersion(
                Integer.parseInt(matcher.group(1)),
                parseOrZero(matcher.group(2)),
                parseOrZero(matcher.group(3))
        ));
    }

    private static int parseOrZero(@Nullable String value) {
        return value == null ? 0 : Integer.parseInt(value);
    }

    int major;
    int minor;
    int patch;
}
