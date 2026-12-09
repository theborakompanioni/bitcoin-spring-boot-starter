package org.tbk.spring.testcontainer.tor.config;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class TorContainerPropertiesTest {

    @Test
    void itShouldRejectInvalidHostPortOnHostPortField() {
        TorContainerProperties.HiddenServiceDefinition sut = new TorContainerProperties.HiddenServiceDefinition();
        sut.setVirtualPort(80);
        sut.setHostPort(0);

        Errors errors = new BeanPropertyBindingResult(sut, "sut");
        sut.validate(sut, errors);

        assertThat(errors.getErrorCount(), is(1));
        assertThat(errors.hasFieldErrors("hostPort"), is(true));
        assertThat(errors.hasFieldErrors("virtualPort"), is(false));
    }

    @Test
    void itShouldRejectInvalidVirtualPortOnVirtualPortField() {
        TorContainerProperties.HiddenServiceDefinition sut = new TorContainerProperties.HiddenServiceDefinition();
        sut.setVirtualPort(0);
        sut.setHostPort(8080);

        Errors errors = new BeanPropertyBindingResult(sut, "sut");
        sut.validate(sut, errors);

        assertThat(errors.getErrorCount(), is(1));
        assertThat(errors.hasFieldErrors("virtualPort"), is(true));
    }
}
