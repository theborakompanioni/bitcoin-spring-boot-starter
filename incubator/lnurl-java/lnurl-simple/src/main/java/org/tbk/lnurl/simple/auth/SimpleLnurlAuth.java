package org.tbk.lnurl.simple.auth;

import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.tbk.lnurl.Lnurl;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.auth.LnurlAuth;
import org.tbk.lnurl.simple.SimpleLnurl;
import org.tbk.lnurl.simple.auth.QueryParameters.Parameter;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.google.common.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

@Slf4j
@Value
public final class SimpleLnurlAuth implements LnurlAuth {

    public static SimpleLnurlAuth create(URI url, K1 k1) {
        return create(url, k1, null);
    }

    // https://example.com?tag=login&k1=hex(32 bytes of random data)&action=login
    public static SimpleLnurlAuth create(URI url, K1 k1, Action action) {
        return createInternal(url, k1, action);
    }

    public static SimpleLnurlAuth parse(Lnurl lnurl) {
        return parse(lnurl.toUri());
    }

    public static SimpleLnurlAuth parse(String uri) {
        return parse(URI.create(uri));
    }

    public static SimpleLnurlAuth parse(URI uri) {
        return parseInternal(uri);
    }

    URI baseUrl;
    K1 k1;
    Action action;

    private SimpleLnurlAuth(URI baseUrl, K1 k1, Action action) {
        this.baseUrl = requireNonNull(baseUrl);
        this.k1 = requireNonNull(k1);
        this.action = action;
    }

    @Override
    public Lnurl toLnurl() {
        return SimpleLnurl.fromUri(toUri());
    }

    @Override
    public Optional<Action> getAction() {
        return Optional.ofNullable(action);
    }

    private URI toUri() {
        List<Parameter> parameters = new ArrayList<>();
        parameters.add(new Parameter(LNURL_AUTH_TAG_KEY, LNURL_AUTH_TAG_PARAM_VALUE));
        parameters.add(new Parameter(LNURL_AUTH_K1_KEY, k1.toHex()));
        this.getAction().ifPresent(it -> parameters.add(new Parameter(LNURL_AUTH_ACTION_KEY, it.getValue())));

        return QueryParameters.set(baseUrl, parameters);
    }

    // https://example.com?tag=login&k1=hex(32 bytes of random data)&action=login
    private static SimpleLnurlAuth createInternal(URI url, K1 k1, Action action) {
        List<Parameter> queryParams = QueryParameters.parse(url);

        for (String key : List.of(LNURL_AUTH_TAG_KEY, LNURL_AUTH_K1_KEY, LNURL_AUTH_ACTION_KEY)) {
            checkArgument(QueryParameters.values(queryParams, key).isEmpty(),
                    "Url must not include '%s' query parameter".formatted(key));
        }

        return new SimpleLnurlAuth(url, k1, action);
    }

    private static SimpleLnurlAuth parseInternal(URI uri) {
        requireNonNull(uri, "'uri' must not be null");

        if (!Lnurl.isSupported(uri)) {
            throw new IllegalArgumentException("Unsupported url: Only 'https' or 'onion' urls allowed");
        }

        List<Parameter> queryParams = QueryParameters.parse(uri);

        List<String> tags = QueryParameters.values(queryParams, LNURL_AUTH_TAG_KEY);
        checkArgument(tags.size() == 1, "Url must include exactly one '%s' query parameter".formatted(LNURL_AUTH_TAG_KEY));
        checkArgument(LNURL_AUTH_TAG_PARAM_VALUE.equals(tags.getFirst()), "Invalid '%s' query parameter: Must have value '%s'"
                .formatted(LNURL_AUTH_TAG_KEY, LNURL_AUTH_TAG_PARAM_VALUE));

        List<String> k1s = QueryParameters.values(queryParams, LNURL_AUTH_K1_KEY);
        checkArgument(k1s.size() == 1, "Url must include exactly one '%s' query parameter".formatted(LNURL_AUTH_K1_KEY));

        List<String> actions = QueryParameters.values(queryParams, LNURL_AUTH_ACTION_KEY);
        checkArgument(actions.size() <= 1, "Url must not include more than one '%s' query parameter".formatted(LNURL_AUTH_ACTION_KEY));
        Action action = actions.isEmpty() ? null : Action.parse(actions.getFirst());

        return new SimpleLnurlAuth(uri, SimpleK1.fromHex(k1s.getFirst()), action);
    }
}
