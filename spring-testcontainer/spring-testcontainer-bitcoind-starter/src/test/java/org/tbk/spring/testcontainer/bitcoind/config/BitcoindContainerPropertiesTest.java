package org.tbk.spring.testcontainer.bitcoind.config;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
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

    @Test
    void itShouldRejectBlankRpcUser() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setRpcuser(" ");

        assertThat(errorCodes(validate(sut), "rpcuser"), contains("rpcuser.invalid"));
    }

    @Test
    void itShouldRejectRpcUserWithWhitespaces() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setRpcuser("my user");

        assertThat(errorCodes(validate(sut), "rpcuser"), contains("rpcuser.unsupported"));
    }

    @Test
    void itShouldRejectBlankRpcPassword() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setRpcpassword(" ");

        assertThat(errorCodes(validate(sut), "rpcpassword"), contains("rpcpassword.invalid"));
    }

    @Test
    void itShouldRejectRpcPasswordWithWhitespaces() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setRpcpassword("my password");

        assertThat(errorCodes(validate(sut), "rpcpassword"), contains("rpcpassword.unsupported"));
    }

    @Test
    void itShouldRejectCommandsWithoutPrefix() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setCommands(List.of("debug=1"));

        assertThat(errorCodes(validate(sut), "commands"), contains("commands.invalid"));
    }

    @Test
    void itShouldRejectCommandsWithWhitespaces() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setCommands(List.of("-uacomment=a b"));

        assertThat(errorCodes(validate(sut), "commands"), contains("commands.unsupported"));
    }

    @Test
    void itShouldRejectEmptyCommands() {
        BitcoindContainerProperties sut = new BitcoindContainerProperties();
        sut.setCommands(List.of(""));

        assertThat(errorCodes(validate(sut), "commands"), contains("commands.invalid"));
    }

    private static Errors validate(BitcoindContainerProperties sut) {
        Errors errors = new BeanPropertyBindingResult(sut, "sut");
        sut.validate(sut, errors);
        return errors;
    }

    private static List<String> errorCodes(Errors errors, String field) {
        return errors.getFieldErrors(field).stream().map(FieldError::getCode).toList();
    }
}
