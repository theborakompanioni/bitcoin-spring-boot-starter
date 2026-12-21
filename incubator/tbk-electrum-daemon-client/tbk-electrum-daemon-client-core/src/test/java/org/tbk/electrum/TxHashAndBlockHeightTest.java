package org.tbk.electrum;

import org.tbk.electrum.model.*;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class TxHashAndBlockHeightTest {

    @Test
    void itShouldMapConfirmedTx() {
        TxHashAndBlockHeight value = ResponseMapper.toTxHashAndBlockHeight(entry(42L));

        assertThat(value.getHeight(), is(Optional.of(42L)));
        assertThat(value.isConfirmed(), is(true));
        assertThat(value.isInMempool(), is(false));
        assertThat(value.isAllInputsConfirmed(), is(true));
    }

    @Test
    void itShouldMapMempoolTxWithConfirmedInputs() {
        TxHashAndBlockHeight value = ResponseMapper.toTxHashAndBlockHeight(entry(0L));

        assertThat(value.getHeight(), is(Optional.empty()));
        assertThat(value.isConfirmed(), is(false));
        assertThat(value.isInMempool(), is(true));
        assertThat(value.isAllInputsConfirmed(), is(true));
    }

    @Test
    void itShouldMapMempoolTxWithUnconfirmedInputs() {
        TxHashAndBlockHeight value = ResponseMapper.toTxHashAndBlockHeight(entry(-1L));

        assertThat(value.getHeight(), is(Optional.empty()));
        assertThat(value.isConfirmed(), is(false));
        assertThat(value.isInMempool(), is(true));
        assertThat(value.isAllInputsConfirmed(), is(false));
    }

    private static AddressHistoryResponse.Entry entry(long height) {
        return AddressHistoryResponse.Entry.builder()
                .txHash("37a90988fc3b99ea9626febbd5a9f451c26e229c29f1f501b12c116253b59756")
                .height(height)
                .build();
    }
}
