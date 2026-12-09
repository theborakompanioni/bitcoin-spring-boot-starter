package org.tbk.bitcoin.regtest.mining;

import org.bitcoinj.base.Sha256Hash;

import java.util.List;

public interface RegtestMiner {

    default List<Sha256Hash> mineBlocks(int count) {
        return mineBlocks(count, new RegtestEaterAddressSupplier());
    }

    List<Sha256Hash> mineBlocks(int count, CoinbaseRewardAddressSupplier addressSupplier);

}

