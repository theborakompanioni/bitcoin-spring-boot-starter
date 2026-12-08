package org.tbk.lightning.lnd.grpc.config;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.grpc.ManagedChannel;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContext;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslContextBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.SslProvider;
import lombok.SneakyThrows;
import org.lightningj.lnd.wrapper.AsynchronousLndAPI;
import org.lightningj.lnd.wrapper.MacaroonClientInterceptor;
import org.lightningj.lnd.wrapper.MacaroonContext;
import org.lightningj.lnd.wrapper.SynchronousLndAPI;
import org.lightningj.lnd.wrapper.autopilot.AsynchronousAutopilotAPI;
import org.lightningj.lnd.wrapper.autopilot.SynchronousAutopilotAPI;
import org.lightningj.lnd.wrapper.chainkit.AsynchronousChainKitAPI;
import org.lightningj.lnd.wrapper.chainkit.SynchronousChainKitAPI;
import org.lightningj.lnd.wrapper.chainnotifier.AsynchronousChainNotifierAPI;
import org.lightningj.lnd.wrapper.chainnotifier.SynchronousChainNotifierAPI;
import org.lightningj.lnd.wrapper.invoices.AsynchronousInvoicesAPI;
import org.lightningj.lnd.wrapper.invoices.SynchronousInvoicesAPI;
import org.lightningj.lnd.wrapper.router.AsynchronousRouterAPI;
import org.lightningj.lnd.wrapper.router.SynchronousRouterAPI;
import org.lightningj.lnd.wrapper.signer.AsynchronousSignerAPI;
import org.lightningj.lnd.wrapper.signer.SynchronousSignerAPI;
import org.lightningj.lnd.wrapper.verrpc.AsynchronousVersionerAPI;
import org.lightningj.lnd.wrapper.verrpc.SynchronousVersionerAPI;
import org.lightningj.lnd.wrapper.walletkit.AsynchronousWalletKitAPI;
import org.lightningj.lnd.wrapper.walletkit.SynchronousWalletKitAPI;
import org.lightningj.lnd.wrapper.walletunlocker.AsynchronousWalletUnlockerAPI;
import org.lightningj.lnd.wrapper.walletunlocker.SynchronousWalletUnlockerAPI;
import org.lightningj.lnd.wrapper.watchtower.AsynchronousWatchtowerAPI;
import org.lightningj.lnd.wrapper.watchtower.SynchronousWatchtowerAPI;
import org.lightningj.lnd.wrapper.wtclient.AsynchronousWatchtowerClientAPI;
import org.lightningj.lnd.wrapper.wtclient.SynchronousWatchtowerClientAPI;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.util.StringUtils;
import org.tbk.lightning.lnd.grpc.LndRpcConfig;
import org.tbk.lightning.lnd.grpc.LndRpcConfigImpl;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.Base64;
import java.util.HexFormat;

import static com.google.common.base.Preconditions.checkArgument;
import static java.util.Objects.requireNonNull;

@AutoConfiguration
@EnableConfigurationProperties(LndClientAutoConfigProperties.class)
@ConditionalOnClass(LndRpcConfig.class)
@ConditionalOnProperty(value = "org.tbk.lightning.lnd.grpc.enabled", havingValue = "true", matchIfMissing = true)
public class LndClientAutoConfiguration {

    static final String LND_RPC_CHANNEL_BEAN_NAME = "lndRpcChannel";

    // same value as used by LightningJ when it creates a channel on its own (50 MiB)
    private static final int LND_RPC_MAX_INBOUND_MESSAGE_SIZE = 50 * 1024 * 1024;

    private final LndClientAutoConfigProperties properties;

    public LndClientAutoConfiguration(LndClientAutoConfigProperties properties) {
        this.properties = requireNonNull(properties);
    }

    static class OnMacaroonSpecified extends AnyNestedCondition {

        OnMacaroonSpecified() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(name = "org.tbk.lightning.lnd.grpc.macaroon-file-path")
        static class OnFilePathSpecified {
        }

        @ConditionalOnProperty(name = "org.tbk.lightning.lnd.grpc.macaroon-base64")
        static class OnRawValueSpecified {
        }
    }

    @Bean("lndRpcMacaroonContext")
    @ConditionalOnMissingBean(name = {"lndRpcMacaroonContext"})
    @Conditional(OnMacaroonSpecified.class)
    MacaroonContext lndRpcMacaroonContext() {
        String hex = HexFormat.of().formatHex(lndRpcMacaroon());
        return () -> hex;
    }

    private byte[] lndRpcMacaroon() {
        if (StringUtils.hasText(properties.getMacaroonFilePath())) {
            return lndRpcMacaroonFromFile();
        } else if (StringUtils.hasText(properties.getMacaroonBase64())) {
            return lndRpcMacaroonFromBase64();
        } else {
            throw new IllegalStateException("Could not find LND macaroon");
        }
    }

    private byte[] lndRpcMacaroonFromBase64() {
        requireNonNull(properties.getMacaroonBase64(), "'macaroonBase64' must not be null");
        return Base64.getDecoder().decode(properties.getMacaroonBase64());
    }

    @SneakyThrows
    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private byte[] lndRpcMacaroonFromFile() {
        requireNonNull(properties.getMacaroonFilePath(), "'macaroonFilePath' must not be null");

        File macaroonFile = new File(properties.getMacaroonFilePath());
        checkArgument(macaroonFile.exists(), "'macaroonFile' must exist");
        checkArgument(macaroonFile.canRead(), "'macaroonFile' must be readable");

        return Files.readAllBytes(macaroonFile.toPath());
    }

    static class OnCertSpecified extends AnyNestedCondition {

        OnCertSpecified() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnProperty(name = "org.tbk.lightning.lnd.grpc.cert-file-path")
        static class OnFilePathSpecified {
        }

        @ConditionalOnProperty(name = "org.tbk.lightning.lnd.grpc.cert-base64")
        static class OnRawValueSpecified {
        }
    }

    @Bean("lndRpcSslContext")
    @ConditionalOnMissingBean(name = {"lndRpcSslContext"})
    @Conditional(OnCertSpecified.class)
    @SneakyThrows
    SslContext lndRpcSslContext() {
        try (ByteArrayInputStream certStream = new ByteArrayInputStream(lndRpcCert())) {
            return GrpcSslContexts.configure(SslContextBuilder.forClient(), SslProvider.OPENSSL)
                    .trustManager(certStream)
                    .build();
        }
    }

    private byte[] lndRpcCert() {
        if (StringUtils.hasText(properties.getCertFilePath())) {
            return readAllBytes(properties.getCertFilePath(), "certFile");
        } else if (StringUtils.hasText(properties.getCertBase64())) {
            return readFromBase64(properties.getCertBase64(), "certBase64");
        } else {
            throw new IllegalStateException("Could not find LND certificate");
        }
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty({
            "org.tbk.lightning.lnd.grpc.host",
            "org.tbk.lightning.lnd.grpc.port"
    })
    @ConditionalOnBean(name = {"lndRpcMacaroonContext", "lndRpcSslContext"})
    LndRpcConfig lndRpcConfig(
            @Qualifier("lndRpcMacaroonContext") MacaroonContext lndRpcMacaroonContext,
            @Qualifier("lndRpcSslContext") SslContext lndRpcSslContext) {
        return LndRpcConfigImpl.builder()
                .host(properties.getHost())
                .port(properties.getPort())
                .macaroonContext(lndRpcMacaroonContext)
                .sslContext(lndRpcSslContext)
                .build();
    }

    /**
     * A single channel shared by all API beans.
     *
     * <p>gRPC channels are designed to be shared: one channel multiplexes all calls (including
     * streaming calls) over a single HTTP/2 connection. Previously, every API bean created its own
     * channel, resulting in more than 20 connections to the same node.
     *
     * <p>The channel is configured exactly like the channels LightningJ creates internally
     * (TLS, macaroon interceptor and max inbound message size). The API beans do not close the
     * channel themselves (closing one of them would shut down the channel for all others) - the
     * channel is shut down gracefully when this bean is destroyed, i.e. after all API beans depending on it.
     */
    @Bean(name = LND_RPC_CHANNEL_BEAN_NAME, destroyMethod = "shutdown")
    @ConditionalOnMissingBean(name = LND_RPC_CHANNEL_BEAN_NAME)
    @ConditionalOnBean(LndRpcConfig.class)
    ManagedChannel lndRpcChannel(LndRpcConfig rpcConfig) {
        return NettyChannelBuilder.forAddress(rpcConfig.getHost(), rpcConfig.getPort())
                .sslContext(rpcConfig.getSslContext())
                .maxInboundMessageSize(LND_RPC_MAX_INBOUND_MESSAGE_SIZE)
                .intercept(new MacaroonClientInterceptor(rpcConfig.getMacaroonContext()))
                .build();
    }

    // ----------- API beans ------------
    // see https://www.lightningj.org/#_available_apis for all available LightningJ APIs

    // ----------- Lightning API beans
    @Bean(name = "synchronousLndAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousLndAPI synchronousLndAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousLndAPI(lndRpcChannel);
    }

    @Bean(name = "lndAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousLndAPI lndAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousLndAPI(lndRpcChannel);
    }

    // ----------- Wallet API beans
    @Bean(name = "synchronousLndWalletUnlockerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousWalletUnlockerAPI synchronousLndWalletUnlockerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousWalletUnlockerAPI(lndRpcChannel);
    }

    @Bean(name = "lndWalletUnlockerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousWalletUnlockerAPI lndWalletUnlockerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousWalletUnlockerAPI(lndRpcChannel);
    }

    // ----------- Autopilot API beans
    @Bean(name = "synchronousLndAutopilotAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousAutopilotAPI synchronousLndAutopilotAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousAutopilotAPI(lndRpcChannel);
    }

    @Bean(name = "lndAutopilotAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousAutopilotAPI lndAutopilotAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousAutopilotAPI(lndRpcChannel);
    }

    // ----------- ChainKit API beans
    @Bean(name = "synchronousLndChainKit", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousChainKitAPI synchronousLndChainKit(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousChainKitAPI(lndRpcChannel);
    }

    @Bean(name = "lndChainKitAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousChainKitAPI lndChainKitAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousChainKitAPI(lndRpcChannel);
    }

    // ----------- ChainNotifier API beans
    @Bean(name = "synchronousLndChainNotifierAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousChainNotifierAPI synchronousLndChainNotifierAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousChainNotifierAPI(lndRpcChannel);
    }

    @Bean(name = "lndChainNotifierAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousChainNotifierAPI lndChainNotifierAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousChainNotifierAPI(lndRpcChannel);
    }

    // ----------- Invoices API beans
    @Bean(name = "synchronousLndInvoiceAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousInvoicesAPI synchronousLndInvoiceAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousInvoicesAPI(lndRpcChannel);
    }

    @Bean(name = "lndInvoiceAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousInvoicesAPI lndInvoiceAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousInvoicesAPI(lndRpcChannel);
    }

    // ----------- Router API beans
    @Bean(name = "synchronousLndRouterAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousRouterAPI synchronousLndRouterAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousRouterAPI(lndRpcChannel);
    }

    @Bean(name = "lndRouterAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousRouterAPI lndRouterAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousRouterAPI(lndRpcChannel);
    }

    // ----------- Signer API beans
    @Bean(name = "synchronousLndSignerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousSignerAPI synchronousLndSignerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousSignerAPI(lndRpcChannel);
    }

    @Bean(name = "lndSignerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousSignerAPI lndSignerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousSignerAPI(lndRpcChannel);
    }

    // ----------- WalletKit API beans
    @Bean(name = "synchronousLndWalletKitAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousWalletKitAPI synchronousLndWalletKitAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousWalletKitAPI(lndRpcChannel);
    }

    @Bean(name = "lndWalletKitAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousWalletKitAPI lndWalletKitAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousWalletKitAPI(lndRpcChannel);
    }

    // ----------- Watchtower API beans
    @Bean(name = "synchronousLndWatchtowerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousWatchtowerAPI synchronousLndWatchtowerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousWatchtowerAPI(lndRpcChannel);
    }

    @Bean(name = "lndWatchtowerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousWatchtowerAPI lndWatchtowerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousWatchtowerAPI(lndRpcChannel);
    }

    // ----------- Watchtower Client API beans
    @Bean(name = "synchronousLndWatchtowerClientAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousWatchtowerClientAPI synchronousLndWatchtowerClientAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousWatchtowerClientAPI(lndRpcChannel);
    }

    @Bean(name = "lndWatchtowerClientAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousWatchtowerClientAPI lndWatchtowerClientAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousWatchtowerClientAPI(lndRpcChannel);
    }

    // ----------- Versioning API beans
    @Bean(name = "synchronousLndVersionerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    SynchronousVersionerAPI synchronousLndVersionerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new SynchronousVersionerAPI(lndRpcChannel);
    }

    @Bean(name = "lndVersionerAPI", destroyMethod = "")
    @ConditionalOnMissingBean
    @ConditionalOnBean(LndRpcConfig.class)
    AsynchronousVersionerAPI lndVersionerAPI(@Qualifier(LND_RPC_CHANNEL_BEAN_NAME) ManagedChannel lndRpcChannel) {
        return new AsynchronousVersionerAPI(lndRpcChannel);
    }

    private static byte[] readFromBase64(String val, String displayName) {
        requireNonNull(val, String.format("'%s' must not be null", displayName));
        try {
            return Base64.getDecoder().decode(val);
        } catch (IllegalArgumentException e) {
            String errorMessage = String.format("Error while decoding '%s'", displayName);
            throw new IllegalStateException(errorMessage, e);
        }
    }

    @SneakyThrows
    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private static byte[] readAllBytes(String fileName, String displayName) {
        requireNonNull(fileName, String.format("'%s' must not be null", displayName));
        File file = new File(fileName);
        checkArgument(file.exists(), String.format("'%s' must exist", displayName));
        checkArgument(file.canRead(), String.format("'%s' must be readable", displayName));

        return Files.readAllBytes(file.toPath());
    }
}