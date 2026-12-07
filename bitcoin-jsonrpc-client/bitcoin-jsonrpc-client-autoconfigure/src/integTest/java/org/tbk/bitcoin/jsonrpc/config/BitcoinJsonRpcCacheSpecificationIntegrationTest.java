package org.tbk.bitcoin.jsonrpc.config;

import com.google.common.cache.CacheBuilderSpec;
import com.google.common.cache.LoadingCache;
import org.bitcoinj.base.Sha256Hash;
import org.bitcoinj.core.Block;
import org.bitcoinj.core.Transaction;
import org.consensusj.bitcoin.json.pojo.BlockInfo;
import org.consensusj.bitcoin.json.pojo.RawTransactionInfo;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.tbk.bitcoin.jsonrpc.cache.BlockCache;
import org.tbk.bitcoin.jsonrpc.cache.BlockInfoCache;
import org.tbk.bitcoin.jsonrpc.cache.RawTransactionInfoCache;
import org.tbk.bitcoin.jsonrpc.cache.TransactionCache;

import java.util.stream.IntStream;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies that every cache is built from its own specification (and not e.g. all from the transaction cache spec).
 */
class BitcoinJsonRpcCacheSpecificationIntegrationTest {

    private static final int LOADED_ENTRIES = 10;

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(BitcoinJsonRpcCacheAutoConfiguration.class))
            .withBean(BitcoinClient.class, BitcoinJsonRpcCacheSpecificationIntegrationTest::mockBitcoinClient);

    @Test
    void itShouldApplyCacheSpecificationPerCache() {
        this.contextRunner.withPropertyValues(
                "org.tbk.bitcoin.jsonrpc-cache.transaction.specification=maximumSize=1",
                "org.tbk.bitcoin.jsonrpc-cache.raw-transaction-info.specification=maximumSize=2",
                "org.tbk.bitcoin.jsonrpc-cache.block.specification=maximumSize=3",
                "org.tbk.bitcoin.jsonrpc-cache.block-info.specification=maximumSize=4"
        ).run(context -> {
            assertThat(sizeAfterLoadingEntries(context.getBean(TransactionCache.class)), is(1L));
            assertThat(sizeAfterLoadingEntries(context.getBean(RawTransactionInfoCache.class)), is(2L));
            assertThat(sizeAfterLoadingEntries(context.getBean(BlockCache.class)), is(3L));
            assertThat(sizeAfterLoadingEntries(context.getBean(BlockInfoCache.class)), is(4L));
        });
    }

    @Test
    void itShouldDisableSingleCache() {
        this.contextRunner.withPropertyValues(
                "org.tbk.bitcoin.jsonrpc-cache.transaction.specification=maximumSize=100",
                "org.tbk.bitcoin.jsonrpc-cache.block.enabled=false"
        ).run(context -> {
            assertThat(sizeAfterLoadingEntries(context.getBean(TransactionCache.class)), is((long) LOADED_ENTRIES));
            assertThat(sizeAfterLoadingEntries(context.getBean(BlockCache.class)), is(0L));
        });
    }

    @Test
    void itShouldApplyDefaultSpecificationIfOnlyEnabledIsConfigured() {
        this.contextRunner.withPropertyValues(
                "org.tbk.bitcoin.jsonrpc-cache.block-info.enabled=true"
        ).run(context -> {
            BitcoinJsonRpcCacheAutoConfigProperties properties = context.getBean(BitcoinJsonRpcCacheAutoConfigProperties.class);
            assertThat(properties.isEnabled(), is(true));
            assertThat(properties.getBlockInfo().getCacheBuilderSpec(),
                    is(CacheBuilderSpec.parse("recordStats,maximumSize=1000,expireAfterAccess=30m")));

            assertThat(sizeAfterLoadingEntries(context.getBean(BlockInfoCache.class)), is((long) LOADED_ENTRIES));
        });
    }

    private static <V> long sizeAfterLoadingEntries(LoadingCache<Sha256Hash, V> cache) {
        IntStream.range(0, LOADED_ENTRIES)
                .mapToObj(i -> Sha256Hash.of(new byte[]{(byte) i}))
                .forEach(cache::getUnchecked);
        cache.cleanUp();
        return cache.size();
    }

    private static BitcoinClient mockBitcoinClient() {
        BitcoinClient client = mock(BitcoinClient.class);
        try {
            when(client.getRawTransaction(any(Sha256Hash.class))).thenReturn(mock(Transaction.class));
            when(client.getRawTransactionInfo(any(Sha256Hash.class))).thenReturn(mock(RawTransactionInfo.class));
            when(client.getBlock(any(Sha256Hash.class))).thenReturn(mock(Block.class));
            when(client.getBlockInfo(any(Sha256Hash.class))).thenReturn(mock(BlockInfo.class));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return client;
    }
}
