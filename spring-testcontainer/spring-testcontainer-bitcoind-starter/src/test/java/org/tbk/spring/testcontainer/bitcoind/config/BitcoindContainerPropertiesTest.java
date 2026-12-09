package org.tbk.spring.testcontainer.bitcoind.config;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class BitcoindContainerPropertiesTest {

    @Test
    void itShouldAcceptOptionsStartingWithNameOfReservedOption() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        // "-signetchallenge" and "-portforward" start with reserved options "-signet" and "-port"
        sut.setCommands(List.of("-signetchallenge=51", "-portforward=0", "-dnsseed=1"));

        Errors errors = new BeanPropertyBindingResult(sut, "sut");
        sut.validate(sut, errors);

        assertThat(errors.getAllErrors().toString(), errors.hasErrors(), is(false));
    }

    @Test
    void itShouldRejectReservedOptions() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setCommands(List.of("-rpcport=1337"));

        Errors errors = new BeanPropertyBindingResult(sut, "sut");
        sut.validate(sut, errors);

        assertThat(errors.hasFieldErrors("commands"), is(true));
    }
}
