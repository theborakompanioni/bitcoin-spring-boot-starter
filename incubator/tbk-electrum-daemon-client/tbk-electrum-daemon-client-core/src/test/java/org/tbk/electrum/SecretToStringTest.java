package org.tbk.electrum;

import org.junit.jupiter.api.Test;
import org.tbk.electrum.common.WalletParams;
import org.tbk.electrum.model.Seed;
import org.tbk.electrum.model.Wallet;
import org.tbk.electrum.rpc.command.CreateParams;
import org.tbk.electrum.rpc.command.CreateResponse;
import org.tbk.electrum.rpc.command.PaytoParams;
import org.tbk.electrum.rpc.command.RestoreParams;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

class SecretToStringTest {
    private static final String SECRET = "s3cr3t";
    private static final String SEED_PHRASE = "abandon ability";

    @Test
    void seed() {
        assertThat(Seed.fromPhrase(SEED_PHRASE).toString(), not(containsString("abandon")));
    }

    @Test
    void wallet() {
        String value = Wallet.builder()
                .seed(Seed.fromPhrase(SEED_PHRASE))
                .path("/wallet")
                .build()
                .toString();

        assertThat(value, not(containsString("abandon")));
        assertThat(value, containsString("/wallet"));
    }

    @Test
    void walletParams() {
        String value = WalletParams.builder()
                .walletPath("/wallet")
                .password(SECRET)
                .build()
                .toString();

        assertThat(value, not(containsString(SECRET)));
        assertThat(value, containsString("/wallet"));
    }

    @Test
    void createParams() {
        assertThat(CreateParams.builder()
                .passphrase(SECRET)
                .password(SECRET)
                .build()
                .toString(), not(containsString(SECRET)));
    }

    @Test
    void createResponse() {
        assertThat(CreateResponse.builder()
                .seed(SEED_PHRASE)
                .path("/wallet")
                .build()
                .toString(), not(containsString("abandon")));
    }

    @Test
    void restoreParams() {
        String value = RestoreParams.builder()
                .text(SEED_PHRASE)
                .passphrase(SECRET)
                .password(SECRET)
                .build()
                .toString();

        assertThat(value, not(containsString("abandon")));
        assertThat(value, not(containsString(SECRET)));
    }

    @Test
    void paytoParams() {
        assertThat(PaytoParams.builder()
                .destination("address")
                .amount("1")
                .password(SECRET)
                .build()
                .toString(), not(containsString(SECRET)));
    }
}
