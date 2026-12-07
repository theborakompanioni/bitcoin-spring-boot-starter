package org.tbk.bitcoin.jsonrpc.config;

import com.google.common.cache.CacheBuilderSpec;
import lombok.Getter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;


@ConfigurationProperties(
        prefix = "org.tbk.bitcoin.jsonrpc-cache",
        ignoreUnknownFields = false
)
@Getter
public class BitcoinJsonRpcCacheAutoConfigProperties {
    private static final CacheBuilderSpec defaultTransactionCacheSpec = CacheBuilderSpec.parse("""
            recordStats,maximumSize=10000,expireAfterAccess=30m
            """);
    private static final CacheBuilderSpec defaultRawTransactionInfoCacheSpec = CacheBuilderSpec.parse("""
            recordStats,maximumSize=10000,expireAfterAccess=30m
            """);
    private static final CacheBuilderSpec defaultBlockCacheSpec = CacheBuilderSpec.parse("""
            recordStats,maximumSize=100,expireAfterAccess=30m
            """);
    private static final CacheBuilderSpec defaultBlockInfoCacheSpec = CacheBuilderSpec.parse("""
            recordStats,maximumSize=1000,expireAfterAccess=30m
            """);

    private final boolean enabled;

    private final CacheBuilderSpecOption transaction;
    private final CacheBuilderSpecOption rawTransactionInfo;
    private final CacheBuilderSpecOption block;
    private final CacheBuilderSpecOption blockInfo;

    @ConstructorBinding
    public BitcoinJsonRpcCacheAutoConfigProperties(@DefaultValue("true") boolean enabled,
                                                   CacheBuilderSpecOption transaction,
                                                   CacheBuilderSpecOption rawTransactionInfo,
                                                   CacheBuilderSpecOption block,
                                                   CacheBuilderSpecOption blockInfo) {
        this.enabled = enabled;
        this.transaction = transaction;
        this.rawTransactionInfo = rawTransactionInfo;
        this.block = block;
        this.blockInfo = blockInfo;
    }

    public CacheBuilderSpecOption getTransaction() {
        return withDefaultSpecification(transaction, defaultTransactionCacheSpec);
    }

    public CacheBuilderSpecOption getRawTransactionInfo() {
        return withDefaultSpecification(rawTransactionInfo, defaultRawTransactionInfoCacheSpec);
    }

    public CacheBuilderSpecOption getBlock() {
        return withDefaultSpecification(block, defaultBlockCacheSpec);
    }

    public CacheBuilderSpecOption getBlockInfo() {
        return withDefaultSpecification(blockInfo, defaultBlockInfoCacheSpec);
    }

    /**
     * Applies the default specification if none is configured (e.g. only 'enabled' is set).
     */
    private static CacheBuilderSpecOption withDefaultSpecification(CacheBuilderSpecOption option, CacheBuilderSpec defaultSpec) {
        if (option == null) {
            return new CacheBuilderSpecOption(true, defaultSpec.toParsableString());
        }
        if (option.getSpecification() == null) {
            return new CacheBuilderSpecOption(option.isEnabled(), defaultSpec.toParsableString());
        }
        return option;
    }

    @Getter
    public static class CacheBuilderSpecOption {

        // field initializers are ignored by constructor binding - use @DefaultValue,
        // otherwise a cache is disabled if only its specification is configured.
        private final boolean enabled;

        private final String specification;

        @ConstructorBinding
        public CacheBuilderSpecOption(@DefaultValue("true") boolean enabled, String specification) {
            this.enabled = enabled;
            this.specification = specification;
        }

        public CacheBuilderSpec getCacheBuilderSpec() {
            return enabled && specification != null ? CacheBuilderSpec.parse(specification) : CacheBuilderSpec.disableCaching();
        }
    }
}
