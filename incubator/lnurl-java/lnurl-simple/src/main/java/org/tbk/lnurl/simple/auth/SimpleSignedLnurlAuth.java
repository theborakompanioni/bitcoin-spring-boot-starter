package org.tbk.lnurl.simple.auth;

import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.tbk.lnurl.Lnurl;
import org.tbk.lnurl.auth.*;
import org.tbk.lnurl.simple.SimpleLnurl;
import org.tbk.lnurl.simple.auth.QueryParameters.Parameter;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static com.google.common.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

@Slf4j
@Value
public final class SimpleSignedLnurlAuth implements SignedLnurlAuth {

    LnurlAuth lnurlAuth;
    LinkingKey linkingKey;
    Signature signature;

    private SimpleSignedLnurlAuth(LnurlAuth lnurlAuth, LinkingKey linkingKey, Signature signature) {
        this.lnurlAuth = requireNonNull(lnurlAuth);
        this.linkingKey = requireNonNull(linkingKey);
        this.signature = requireNonNull(signature);
    }

    public static SimpleSignedLnurlAuth create(LnurlAuth lnurlAuth, LinkingKey linkingKey, Signature signature) {
        return new SimpleSignedLnurlAuth(lnurlAuth, linkingKey, signature);
    }

    public static SimpleSignedLnurlAuth parse(String uri) {
        return from(URI.create(uri));
    }

    public static SimpleSignedLnurlAuth from(Lnurl lnurl) {
        return from(lnurl.toUri());
    }

    public static SimpleSignedLnurlAuth from(URI uri) {
        requireNonNull(uri, "'uri' must not be null");

        SimpleLnurlAuth lnurlAuth = SimpleLnurlAuth.parse(uri);
        List<Parameter> queryParams = QueryParameters.parse(uri);

        List<String> keys = QueryParameters.values(queryParams, LNURL_AUTH_KEY_KEY);
        checkArgument(keys.size() == 1, "Url must include exactly one '" + LNURL_AUTH_KEY_KEY + "' query parameter");

        List<String> sigs = QueryParameters.values(queryParams, LNURL_AUTH_SIG_KEY);
        checkArgument(sigs.size() == 1, "Url must include exactly one '" + LNURL_AUTH_SIG_KEY + "' query parameter");

        return new SimpleSignedLnurlAuth(lnurlAuth, SimpleLinkingKey.fromHex(keys.getFirst()), SimpleSignature.fromHex(sigs.getFirst()));
    }

    @Override
    public Lnurl toLnurl() {
        return SimpleLnurl.fromUri(toUri());
    }

    @Override
    public K1 getK1() {
        return this.lnurlAuth.getK1();
    }

    @Override
    public Optional<Action> getAction() {
        return this.lnurlAuth.getAction();
    }

    private URI toUri() {
        return QueryParameters.set(this.lnurlAuth.toLnurl().toUri(), List.of(
                new Parameter(LNURL_AUTH_SIG_KEY, this.signature.toHex()),
                new Parameter(LNURL_AUTH_KEY_KEY, this.linkingKey.toHex())
        ));
    }
}
