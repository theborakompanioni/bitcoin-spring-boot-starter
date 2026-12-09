package org.tbk.bitcoin.jsonrpc.config;

import com.google.common.base.Suppliers;
import com.google.common.primitives.Doubles;
import com.google.common.primitives.Longs;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.common.lang.NonNullApi;
import io.micrometer.common.lang.NonNullFields;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.binder.cache.GuavaCacheMetrics;
import lombok.extern.slf4j.Slf4j;
import org.consensusj.bitcoin.json.pojo.BlockChainInfo;
import org.consensusj.bitcoin.json.pojo.NetworkInfo;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.tbk.bitcoin.jsonrpc.cache.CacheFacade;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

import static java.util.Objects.requireNonNull;

@AutoConfiguration
@ConditionalOnProperty(value = "org.tbk.bitcoin.jsonrpc.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnClass({
        MeterBinder.class,
        BitcoinClient.class
})
@AutoConfigureAfter({
        BitcoinJsonRpcClientAutoConfiguration.class,
        BitcoinJsonRpcCacheAutoConfiguration.class
})
public class BitcoinJsonRpcMetricsConfiguration {

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(CacheFacade.class)
    public static class BitcoinJsonRpcCacheMetricsConfiguration {

        @Bean
        @ConditionalOnBean(CacheFacade.class)
        MeterBinder bitcoinJsonRpcCacheMetrics(CacheFacade cache) {
            return (registry) -> {
                GuavaCacheMetrics.monitor(registry, cache.block(), "block", Collections.emptyList());
                GuavaCacheMetrics.monitor(registry, cache.blockInfo(), "blockInfo", Collections.emptyList());
                GuavaCacheMetrics.monitor(registry, cache.tx(), "tx", Collections.emptyList());
                GuavaCacheMetrics.monitor(registry, cache.txInfo(), "txInfo", Collections.emptyList());
            };
        }

    }

    @Bean
    @ConditionalOnSingleCandidate(BitcoinClient.class)
    BitcoinJsonRpcClientMetrics bitcoinJsonRpcClientMetrics(BitcoinClient client) {
        return new BitcoinJsonRpcClientMetrics(client);
    }

    @Slf4j
    @NonNullApi
    @NonNullFields
    @SuppressFBWarnings(value = "SECCRLFLOG", justification = "reasonable usage")
    public static class BitcoinJsonRpcClientMetrics implements MeterBinder {
        private static final Function<Object, Optional<String>> tryParseString = (obj) -> Optional.ofNullable(obj)
                .map(Object::toString);
        private static final Function<Object, Optional<Double>> tryParseDouble = (obj) -> tryParseString.andThen(it -> it
                        .map(Doubles::tryParse))
                .apply(obj);
        private static final Function<Object, Optional<Long>> tryParseLong = (obj) -> tryParseString.andThen(it -> it
                        .map(Longs::tryParse))
                .apply(obj);

        private final BitcoinClient client;
        private final Iterable<Tag> tags;
        private final String network;

        private final Supplier<Optional<BlockChainInfo>> blockChainInfoSupplier = Suppliers
                .memoizeWithExpiration(this::fetchBlockChainInfo, 1, TimeUnit.SECONDS);

        private final Supplier<Optional<NetworkInfo>> networkInfoSupplier = Suppliers
                .memoizeWithExpiration(this::fetchNetworkInfo, 1, TimeUnit.SECONDS);

        private final Supplier<Optional<Map<String, Object>>> mempoolInfoSupplier = Suppliers
                .memoizeWithExpiration(this::fetchMempoolInfo, 1, TimeUnit.SECONDS);

        private final Supplier<Optional<Map<String, Object>>> memoryInfoSupplier = Suppliers
                .memoizeWithExpiration(this::fetchMemoryInfo, 1, TimeUnit.SECONDS);

        public BitcoinJsonRpcClientMetrics(BitcoinClient client) {
            this(client, Tags.empty().stream().toList());
        }

        @SuppressFBWarnings(value = "EI_EXPOSE_REP2", justification = "class from external dependency")
        public BitcoinJsonRpcClientMetrics(BitcoinClient client, Collection<Tag> tags) {
            this.client = requireNonNull(client);
            this.tags = List.copyOf(requireNonNull(tags));

            this.network = Optional.of(client.getNetwork())
                    .map(org.bitcoinj.base.Network::id)
                    .orElse("unknown");
        }

        @Override
        public void bindTo(MeterRegistry registry) {
            registerBlockchainInfo(registry);
            registerNetworkInfo(registry);
            registerMempoolInfo(registry);
            registerMemoryInfo(registry);
        }

        private Optional<BlockChainInfo> fetchBlockChainInfo() {
            try {
                return Optional.of(client.getBlockChainInfo());
            } catch (IOException e) {
                log.warn("Error while fetching 'blockchaininfo' from bitcoin jsonrpc client: {}", e.getMessage());
                return Optional.empty();
            }
        }

        private Optional<NetworkInfo> fetchNetworkInfo() {
            try {
                return Optional.of(client.getNetworkInfo());
            } catch (IOException e) {
                log.warn("Error while fetching 'networkinfo' from bitcoin jsonrpc client: {}", e.getMessage());
                return Optional.empty();
            }
        }

        /**
         * Returns a map containing mempool info. e.g.
         * {
         * "size": xxxxx,               (numeric) Current tx count
         * "bytes": xxxxx,              (numeric) Sum of all virtual transaction sizes as defined in BIP 141. Differs from actual serialized size because witness data is discounted
         * "usage": xxxxx,              (numeric) Total memory usage for the mempool
         * "maxmempool": xxxxx,         (numeric) Maximum memory usage for the mempool
         * "mempoolminfee": xxxxx       (numeric) Minimum fee rate in BTC/kB for tx to be accepted. Is the maximum of minrelaytxfee and minimum mempool fee
         * "minrelaytxfee": xxxxx       (numeric) Current minimum relay fee for transactions
         * }
         */
        private Optional<Map<String, Object>> fetchMempoolInfo() {
            try {
                return asMap(client.send("getmempoolinfo"));
            } catch (IOException e) {
                log.warn("Error while fetching 'mempoolinfo' from bitcoin jsonrpc client: {}", e.getMessage());
                return Optional.empty();
            }
        }

        /**
         * {
         * "used": xxxxx,          (numeric) Number of bytes used
         * "free": xxxxx,          (numeric) Number of bytes available in current arenas
         * "total": xxxxxxx,       (numeric) Total number of bytes managed
         * "locked": xxxxxx,       (numeric) Amount of bytes that succeeded locking. If this number is smaller than total, locking pages failed at some point and key data could be swapped to disk.
         * "chunks_used": xxxxx,   (numeric) Number allocated chunks
         * "chunks_free": xxxxx,   (numeric) Number unused chunks
         * }
         */
        @SuppressWarnings("unchecked")
        private Optional<Map<String, Object>> fetchMemoryInfo() {
            try {
                return asMap(client.send("getmemoryinfo"))
                        .map(it -> it.get("locked"))
                        .map(it -> (Map<String, Object>) it);
            } catch (IOException e) {
                log.warn("Error while fetching 'getmemoryinfo' from bitcoin jsonrpc client: {}", e.getMessage());
                return Optional.empty();
            }
        }

        @SuppressWarnings("unchecked")
        private Optional<Map<String, Object>> asMap(Object value) {
            return value instanceof Map<?, ?> ? Optional.of((Map<String, Object>) value) : Optional.empty();
        }

        private void registerBlockchainInfo(MeterRegistry registry) {
            gauge(registry, "bitcoin.blockchain.blocks", "Number of all blocks in the chain",
                    () -> blockChainInfoSupplier.get().map(BlockChainInfo::getBlocks).orElse(-1));
            gauge(registry, "bitcoin.blockchain.headers", "Number of all block headers",
                    () -> blockChainInfoSupplier.get().map(BlockChainInfo::getHeaders).orElse(-1));
            gauge(registry, "bitcoin.blockchain.difficulty", "Number representing the proof-of-work difficulty",
                    () -> blockChainInfoSupplier.get().map(BlockChainInfo::getDifficulty).map(BigDecimal::doubleValue).orElse(-1d));
            gauge(registry, "bitcoin.blockchain.verification.progress", "Number representing an estimate of the verification progress [0..1]",
                    () -> blockChainInfoSupplier.get().map(BlockChainInfo::getVerificationProgress).map(BigDecimal::doubleValue).orElse(-1d));
        }

        private void registerNetworkInfo(MeterRegistry registry) {
            gauge(registry, "bitcoin.network.connections", "Number of connections",
                    () -> networkInfoSupplier.get().map(NetworkInfo::getConnections).orElse(-1));
            gauge(registry, "bitcoin.network.timeoffset", "The time offset",
                    () -> networkInfoSupplier.get().map(NetworkInfo::getTimeOffset).orElse(-1));
            gauge(registry, "bitcoin.network.version", "The server version",
                    () -> networkInfoSupplier.get().map(NetworkInfo::getVersion).orElse(-1));
        }

        private void registerMempoolInfo(MeterRegistry registry) {
            gauge(registry, "bitcoin.mempool.size", "Current tx count",
                    entry(mempoolInfoSupplier, "size", tryParseLong));
            gauge(registry, "bitcoin.mempool.bytes", "Sum of all virtual transaction sizes as defined in BIP 141. Differs from actual serialized size because witness data is discounted",
                    entry(mempoolInfoSupplier, "bytes", tryParseLong));
            gauge(registry, "bitcoin.mempool.usage", "Total memory usage for the mempool",
                    entry(mempoolInfoSupplier, "usage", tryParseLong));
            gauge(registry, "bitcoin.mempool.maxmempool", "Maximum memory usage for the mempool",
                    entry(mempoolInfoSupplier, "maxmempool", tryParseLong));
            gauge(registry, "bitcoin.mempool.mempoolminfee", "Minimum fee rate in BTC/kB for tx to be accepted. Is the maximum of minrelaytxfee and minimum mempool fee",
                    entry(mempoolInfoSupplier, "mempoolminfee", tryParseDouble));
            gauge(registry, "bitcoin.mempool.minrelaytxfee", "Current minimum relay fee for transactions",
                    entry(mempoolInfoSupplier, "minrelaytxfee", tryParseDouble));
        }

        private void registerMemoryInfo(MeterRegistry registry) {
            gauge(registry, "bitcoin.memory.used", "Number of bytes used",
                    entry(memoryInfoSupplier, "used", tryParseLong));
            gauge(registry, "bitcoin.memory.free", "Number of bytes available in current arenas",
                    entry(memoryInfoSupplier, "free", tryParseLong));
            gauge(registry, "bitcoin.memory.total", "Total number of bytes managed",
                    entry(memoryInfoSupplier, "total", tryParseLong));
            gauge(registry, "bitcoin.memory.locked", "Amount of bytes that succeeded locking. If this number is smaller than total, locking pages failed at some point and key data could be swapped to disk.",
                    entry(memoryInfoSupplier, "locked", tryParseLong));
            gauge(registry, "bitcoin.memory.chunks.used", "Number of allocated chunks",
                    entry(memoryInfoSupplier, "chunks_used", tryParseLong));
            gauge(registry, "bitcoin.memory.chunks.free", "Number of unused chunks",
                    entry(memoryInfoSupplier, "chunks_free", tryParseLong));
        }

        private static Supplier<Number> entry(Supplier<Optional<Map<String, Object>>> info,
                                              String key,
                                              Function<Object, ? extends Optional<? extends Number>> parser) {
            return () -> info.get()
                    .map(it -> it.get(key))
                    .<Number>flatMap(parser)
                    .orElse(-1);
        }

        private void gauge(MeterRegistry registry, String name, String description, Supplier<? extends Number> value) {
            // the client is used as state object, as gauges only hold a weak reference to it
            Gauge.builder(name, client, ignored -> value.get().doubleValue())
                    .tags(tags).tag("network", this.network)
                    .description(description)
                    .register(registry);
        }
    }
}
