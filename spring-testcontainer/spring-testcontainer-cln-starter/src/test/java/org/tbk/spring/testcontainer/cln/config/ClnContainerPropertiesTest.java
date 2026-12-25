package org.tbk.spring.testcontainer.cln.config;

import org.junit.jupiter.api.Test;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.validation.MapBindingResult;

import java.util.HashMap;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;

class ClnContainerPropertiesTest {

    @Test
    void itShouldAcceptValidCommands() {
        Errors errors = validate(List.of("--bitcoin-rpcuser=myrpcuser", "--bitcoin-rpcpassword=correcthorsebatterystaple"));

        assertThat(errors.getAllErrors().toString(), errors.hasErrors(), is(false));
    }

    @Test
    void itShouldRejectBlankRpcUser() {
        Errors errors = validate(List.of("--bitcoin-rpcuser="));

        assertThat(errorCodes(errors, "rpcuser"), contains("rpcuser.invalid"));
    }

    @Test
    void itShouldRejectRpcUserWithWhitespaces() {
        Errors errors = validate(List.of("--bitcoin-rpcuser=my user"));

        assertThat(errorCodes(errors, "rpcuser"), contains("rpcuser.unsupported"));
        assertThat(errorCodes(errors, "commands"), contains("commands.unsupported"));
    }

    @Test
    void itShouldRejectBlankRpcPassword() {
        Errors errors = validate(List.of("--bitcoin-rpcpassword="));

        assertThat(errorCodes(errors, "rpcpass"), contains("rpcpassword.invalid"));
    }

    @Test
    void itShouldRejectRpcPasswordWithWhitespaces() {
        Errors errors = validate(List.of("--bitcoin-rpcpassword=my password"));

        assertThat(errorCodes(errors, "rpcpass"), contains("rpcpassword.unsupported"));
        assertThat(errorCodes(errors, "commands"), contains("commands.unsupported"));
    }

    @Test
    void itShouldRejectReservedCommands() {
        Errors errors = validate(List.of("--bitcoin-rpcport=1"));

        assertThat(errorCodes(errors, "commands"), contains("commands.reserved"));
    }

    @Test
    void itShouldRejectCommandsWithoutPrefix() {
        Errors errors = validate(List.of("-alias=test"));

        assertThat(errorCodes(errors, "commands"), contains("commands.invalid"));
    }

    @Test
    void itShouldRejectEmptyCommands() {
        Errors errors = validate(List.of(""));

        assertThat(errorCodes(errors, "commands"), contains("commands.invalid"));
    }

    private static Errors validate(List<String> commands) {
        ClnContainerProperties sut = new ClnContainerProperties();
        sut.setCommands(commands);

        // like spring boot, report errors on fields that are not bean properties (e.g. "rpcuser")
        Errors errors = new MapBindingResult(new HashMap<>(), "sut");
        sut.validate(sut, errors);
        return errors;
    }

    private static List<String> errorCodes(Errors errors, String field) {
        return errors.getFieldErrors(field).stream().map(FieldError::getCode).toList();
    }
}
