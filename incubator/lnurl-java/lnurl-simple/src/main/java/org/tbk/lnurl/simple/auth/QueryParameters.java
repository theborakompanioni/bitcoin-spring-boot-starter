package org.tbk.lnurl.simple.auth;

import org.jspecify.annotations.Nullable;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads and writes form-encoded query parameters.
 */
final class QueryParameters {

    record Parameter(String name, @Nullable String value) {
    }

    private QueryParameters() {
        throw new UnsupportedOperationException();
    }

    /**
     * Parses the query of the given uri. Pairs are separated by '&amp;' or ';' - pairs without a name are dropped.
     */
    static List<Parameter> parse(URI uri) {
        String query = uri.getRawQuery();
        if (query == null) {
            return List.of();
        }

        List<Parameter> parameters = new ArrayList<>();
        for (String pair : query.split("[&;]")) {
            int separatorIndex = pair.indexOf('=');
            String name = separatorIndex < 0 ? pair : pair.substring(0, separatorIndex);
            if (!name.isEmpty()) {
                String value = separatorIndex < 0 ? null : decode(pair.substring(separatorIndex + 1));
                parameters.add(new Parameter(decode(name), value));
            }
        }
        return parameters;
    }

    /**
     * Returns the values of all parameters with the given name, in order (a parameter without value is {@code null}).
     */
    static List<@Nullable String> values(List<Parameter> parameters, String name) {
        return parameters.stream()
                .filter(it -> it.name().equals(name))
                .map(Parameter::value)
                .toList();
    }

    /**
     * Returns the uri with the given parameters replacing existing ones of the same name, appended at the end.
     * All parameters of the query are form-encoded.
     */
    static URI set(URI uri, List<Parameter> parameters) {
        Set<String> names = parameters.stream().map(Parameter::name).collect(Collectors.toSet());

        List<Parameter> result = new ArrayList<>(parse(uri));
        result.removeIf(it -> names.contains(it.name()));
        result.addAll(parameters);

        String query = result.stream()
                .map(it -> it.value() == null ? encode(it.name()) : encode(it.name()) + "=" + encode(it.value()))
                .collect(Collectors.joining("&"));

        StringBuilder sb = new StringBuilder();
        if (uri.getScheme() != null) {
            sb.append(uri.getScheme()).append(':');
        }
        if (uri.getRawAuthority() != null) {
            sb.append("//").append(uri.getRawAuthority());
        }
        if (uri.getRawPath() != null) {
            sb.append(uri.getRawPath());
        }
        sb.append('?').append(query);
        if (uri.getRawFragment() != null) {
            sb.append('#').append(uri.getRawFragment());
        }
        return URI.create(sb.toString());
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
