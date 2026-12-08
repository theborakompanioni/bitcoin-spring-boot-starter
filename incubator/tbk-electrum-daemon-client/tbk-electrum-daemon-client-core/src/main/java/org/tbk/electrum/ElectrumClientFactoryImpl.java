package org.tbk.electrum;

import com.github.arteam.simplejsonrpc.client.JsonRpcClient;
import com.github.arteam.simplejsonrpc.client.Transport;
import org.apache.http.Header;
import org.apache.http.HttpHeaders;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.message.BasicHeader;
import org.apache.http.util.EntityUtils;
import org.tbk.electrum.rpc.ElectrumDaemonRpcService;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import static com.google.common.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

public class ElectrumClientFactoryImpl implements ElectrumClientFactory {

    /**
     * Upper bound for establishing a TCP connection to the daemon.
     *
     * <p>Without it, a request to an unreachable host blocks until the operating system gives up
     * (which can take minutes). Note: There is intentionally no read (socket) timeout, as some calls
     * (e.g. 'waitforsync') block on the daemon side until their condition is met.
     */
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(30);

    private final Duration connectTimeout;

    public ElectrumClientFactoryImpl() {
        this(DEFAULT_CONNECT_TIMEOUT);
    }

    public ElectrumClientFactoryImpl(Duration connectTimeout) {
        this.connectTimeout = requireNonNull(connectTimeout);
        // a value of 0 milliseconds would be interpreted as "infinite" by the http client
        checkArgument(connectTimeout.toMillis() >= 1, "'connectTimeout' must be at least 1 millisecond");
        checkArgument(connectTimeout.toMillis() <= Integer.MAX_VALUE, "'connectTimeout' must not exceed %s milliseconds", Integer.MAX_VALUE);
    }

    @Override
    public ElectrumClient create(URI uri, String username, String password) {
        CloseableHttpClient httpClient = httpClient();
        Transport transport = transport(httpClient, uri, username, password);
        ElectrumDaemonRpcService delegate = electrumDaemonRpcService(transport);

        return new ElectrumClientImpl(delegate, httpClient);
    }

    private ElectrumDaemonRpcService electrumDaemonRpcService(Transport transport) {
        return jsonRpcClient(transport).onDemand(ElectrumDaemonRpcService.class);
    }

    private JsonRpcClient jsonRpcClient(Transport transport) {
        return new JsonRpcClient(transport);
    }

    private Transport transport(CloseableHttpClient httpClient, URI uri, String username, String password) {
        Header authHeader = basicAuthHeader(username, password);

        return request -> {
            HttpPost post = new HttpPost(uri);
            post.setHeader(authHeader);
            post.setEntity(new StringEntity(request, StandardCharsets.UTF_8));
            post.setHeader(HttpHeaders.CONTENT_TYPE, ContentType.APPLICATION_JSON.toString());
            try (CloseableHttpResponse httpResponse = httpClient.execute(post)) {
                return EntityUtils.toString(httpResponse.getEntity(), StandardCharsets.UTF_8);
            }
        };
    }

    private static Header basicAuthHeader(String username, String password) {
        String auth = "%s:%s".formatted(username, password);
        byte[] encodedAuth = Base64.getEncoder().encode(auth.getBytes(StandardCharsets.UTF_8));
        String authHeaderValue = "Basic %s".formatted(new String(encodedAuth, StandardCharsets.UTF_8));

        return new BasicHeader(HttpHeaders.AUTHORIZATION, authHeaderValue);
    }

    RequestConfig requestConfig() {
        return RequestConfig.custom()
                .setConnectTimeout(Math.toIntExact(connectTimeout.toMillis()))
                .build();
    }

    private CloseableHttpClient httpClient() {
        return HttpClientBuilder.create()
                .setDefaultRequestConfig(requestConfig())
                .disableAuthCaching()
                .disableAutomaticRetries()
                .disableRedirectHandling()
                .disableCookieManagement()
                .build();
    }
}
