package org.tbk.electrum.model;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.rpc.command.DeserializeResponse;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;

class TxTest {
    private static final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void itShouldMapDeserializeResponse() {
        DeserializeResponse response = jsonMapper.readValue("""
                {
                  "version": 2,
                  "locktime": 4294967295,
                  "inputs": [{
                    "prevout_hash": "37a90988fc3b99ea9626febbd5a9f451c26e229c29f1f501b12c116253b59756",
                    "prevout_n": 1,
                    "coinbase": false,
                    "nsequence": 4294967293,
                    "scriptSig": "",
                    "address": "bcrt1q0jllwku5ljdwfa0fxpsxtl2fcqex0apptnsw9n",
                    "value_sats": 42000
                  }],
                  "outputs": [{
                    "address": "bcrt1qyxgzvy4k99fnpzhxmljtp65n8852dls48lujka",
                    "scriptpubkey": "001421902612b62953308ae6dfe4b0ea9339e8a6fe15",
                    "value_sats": 21000
                  }]
                }
                """, DeserializeResponse.class);

        Tx tx = Tx.from(response);

        assertThat(tx.getLocktime(), is(4_294_967_295L));
        assertThat(tx.getInputs(), hasSize(1));
        assertThat(tx.getInputs().getFirst().getTxHash(), is("37a90988fc3b99ea9626febbd5a9f451c26e229c29f1f501b12c116253b59756"));
        assertThat(tx.getInputs().getFirst().getOutputIndex(), is(1L));
        assertThat(tx.getInputs().getFirst().getSequenceNumber(), is(4_294_967_293L));
        assertThat(tx.getInputs().getFirst().getValue(), is(Optional.of(TxoValue.of(42_000L))));
        assertThat(tx.getOutputs(), hasSize(1));
        assertThat(tx.getOutputs().getFirst().getValue(), is(TxoValue.of(21_000L)));
        assertThat(tx.getOutputs().getFirst().getAddress(), is(Optional.of("bcrt1qyxgzvy4k99fnpzhxmljtp65n8852dls48lujka")));
    }

    @Test
    void itShouldMapMissingInputValueToEmpty() {
        DeserializeResponse response = jsonMapper.readValue("""
                {
                  "version": 2,
                  "locktime": 0,
                  "inputs": [{
                    "prevout_hash": "37a90988fc3b99ea9626febbd5a9f451c26e229c29f1f501b12c116253b59756",
                    "prevout_n": 0,
                    "nsequence": 4294967293,
                    "scriptSig": ""
                  }],
                  "outputs": []
                }
                """, DeserializeResponse.class);

        assertThat(Tx.from(response).getInputs().getFirst().getValue(), is(Optional.empty()));
    }
}
