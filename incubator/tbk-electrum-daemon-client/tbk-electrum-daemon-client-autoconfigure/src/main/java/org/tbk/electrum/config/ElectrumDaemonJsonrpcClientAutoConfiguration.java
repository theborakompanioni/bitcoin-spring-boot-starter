package org.tbk.electrum.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.ElectrumClientFactory;

import static java.util.Objects.requireNonNull;

@AutoConfiguration
@EnableConfigurationProperties(ElectrumDaemonJsonrpcClientProperties.class)
@ConditionalOnClass(ElectrumClientFactory.class)
@ConditionalOnProperty(value = "org.tbk.bitcoin.electrum-daemon.jsonrpc.enabled", havingValue = "true")
public class ElectrumDaemonJsonrpcClientAutoConfiguration {

    private final ElectrumDaemonJsonrpcClientProperties properties;

    public ElectrumDaemonJsonrpcClientAutoConfiguration(ElectrumDaemonJsonrpcClientProperties properties) {
        this.properties = requireNonNull(properties);
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    ElectrumDaemon electrumDaemon(ElectrumDaemonJsonrpcConfig config) {
        return new ElectrumClientFactory(config.getConnectTimeout(), config.getRequestTimeout())
                .create(config.getUri(), config.getUsername(), config.getPassword());
    }

    @Bean
    @ConditionalOnMissingBean
    ElectrumDaemonJsonrpcConfig electrumDaemonJsonrpcConfig(ObjectProvider<ElectrumDaemonJsonrpcConfigBuilderCustomizer> rpcConfigBuilderCustomizer) {
        ElectrumDaemonJsonrpcConfigBuilder rpcConfigBuilder = new ElectrumDaemonJsonrpcConfigBuilder()
                .host(properties.getRpchost())
                .port(properties.getRpcport())
                .username(properties.getRpcuser())
                .password(properties.getRpcpassword())
                .connectTimeout(properties.getConnectTimeout())
                .requestTimeout(properties.getRequestTimeout());

        rpcConfigBuilderCustomizer.orderedStream().forEach(customizer -> customizer.customize(rpcConfigBuilder));

        return rpcConfigBuilder.build();
    }
}
