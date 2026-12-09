package org.tbk.bitcoin.jsonrpc.config;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import lombok.Builder;
import lombok.NonNull;
import org.bitcoinj.core.Block;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.core.Transaction;
import org.consensusj.bitcoin.json.pojo.BlockInfo;
import org.consensusj.bitcoin.json.pojo.RawTransactionInfo;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.tbk.bitcoin.jsonrpc.cache.*;

import java.io.IOException;

import static java.util.Objects.requireNonNull;

@AutoConfiguration
@EnableConfigurationProperties(BitcoinJsonRpcCacheAutoConfigProperties.class)
@ConditionalOnClass({
        CacheFacade.class,
        BitcoinClient.class
})
@ConditionalOnProperty(value = "org.tbk.bitcoin.jsonrpc-cache.enabled", havingValue = "true", matchIfMissing = true)
@AutoConfigureAfter(BitcoinJsonRpcClientAutoConfiguration.class)
public class BitcoinJsonRpcCacheAutoConfiguration {

    private final BitcoinJsonRpcCacheAutoConfigProperties properties;

    public BitcoinJsonRpcCacheAutoConfiguration(BitcoinJsonRpcCacheAutoConfigProperties properties) {
        this.properties = requireNonNull(properties);
    }

    @Bean
    @ConditionalOnSingleCandidate(BitcoinClient.class)
    @ConditionalOnMissingBean(TransactionCache.class)
    TransactionCache bitcoinJsonRpcTransactionCache(BitcoinClient bitcoinClient) {
        LoadingCache<Sha256Hash, Transaction> cache = CacheBuilder.from(properties.getTransaction().getCacheBuilderSpec())
                .build(loader(bitcoinClient::getRawTransaction));

        return new TransactionCache(cache);
    }

    @Bean
    @ConditionalOnSingleCandidate(BitcoinClient.class)
    @ConditionalOnMissingBean(RawTransactionInfoCache.class)
    RawTransactionInfoCache bitcoinJsonRpcRawTransactionInfoCache(BitcoinClient bitcoinClient) {
        LoadingCache<Sha256Hash, RawTransactionInfo> cache = CacheBuilder.from(properties.getRawTransactionInfo().getCacheBuilderSpec())
                .build(loader(bitcoinClient::getRawTransactionInfo));
        return new RawTransactionInfoCache(cache);
    }

    @Bean
    @ConditionalOnSingleCandidate(BitcoinClient.class)
    @ConditionalOnMissingBean(BlockCache.class)
    BlockCache bitcoinJsonRpcBlockCache(BitcoinClient bitcoinClient) {
        LoadingCache<Sha256Hash, Block> cache = CacheBuilder.from(properties.getBlock().getCacheBuilderSpec())
                .build(loader(bitcoinClient::getBlock));
        return new BlockCache(cache);
    }

    @Bean
    @ConditionalOnSingleCandidate(BitcoinClient.class)
    @ConditionalOnMissingBean(BlockInfoCache.class)
    BlockInfoCache bitcoinJsonRpcBlockInfoCache(BitcoinClient bitcoinClient) {
        LoadingCache<Sha256Hash, BlockInfo> cache = CacheBuilder.from(properties.getBlockInfo().getCacheBuilderSpec())
                .build(loader(bitcoinClient::getBlockInfo));
        return new BlockInfoCache(cache);
    }

    @Bean
    @ConditionalOnBean({
            TransactionCache.class,
            RawTransactionInfoCache.class,
            BlockCache.class,
            BlockInfoCache.class,
    })
    @ConditionalOnMissingBean(CacheFacade.class)
    CacheFacade bitcoinJsonRpcCacheFacade(TransactionCache transactionCache,
                                          RawTransactionInfoCache rawTransactionInfoCache,
                                          BlockCache blockCache,
                                          BlockInfoCache blockInfoCache) {
        return SimpleCacheFacade.builder()
                .transactionCache(transactionCache)
                .rawTransactionInfoCache(rawTransactionInfoCache)
                .blockCache(blockCache)
                .blockInfoCache(blockInfoCache)
                .build();
    }

    private static <V> CacheLoader<Sha256Hash, V> loader(IoFunction<V> loader) {
        return CacheLoader.from(key -> {
            try {
                return loader.apply(key);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }

    @FunctionalInterface
    private interface IoFunction<V> {
        V apply(Sha256Hash key) throws IOException;
    }

    @Builder
    public static class SimpleCacheFacade implements CacheFacade {
        @NonNull
        private final TransactionCache transactionCache;

        @NonNull
        private final RawTransactionInfoCache rawTransactionInfoCache;

        @NonNull
        private final BlockInfoCache blockInfoCache;

        @NonNull
        private final BlockCache blockCache;

        @Override
        public TransactionCache tx() {
            return transactionCache;
        }

        @Override
        public RawTransactionInfoCache txInfo() {
            return rawTransactionInfoCache;
        }

        @Override
        public BlockInfoCache blockInfo() {
            return blockInfoCache;
        }

        @Override
        public BlockCache block() {
            return blockCache;
        }
    }
}
