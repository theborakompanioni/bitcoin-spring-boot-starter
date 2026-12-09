package org.tbk.bitcoin.regtest.mining;

import org.bitcoinj.base.Sha256Hash;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;

class RegtestMinerTest {

    @Test
    void defaultMethodPassesRequestedBlockCount() {
        AtomicInteger requestedCount = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();

        RegtestMiner sut = (count, addressSupplier) -> {
            assertThat(addressSupplier, is(instanceOf(RegtestEaterAddressSupplier.class)));
            calls.incrementAndGet();
            requestedCount.set(count);
            return Collections.nCopies(count, Sha256Hash.ZERO_HASH);
        };

        List<Sha256Hash> blockHashes = sut.mineBlocks(5);

        assertThat(calls.get(), is(1));
        assertThat(requestedCount.get(), is(5));
        assertThat(blockHashes.size(), is(5));
    }
}
