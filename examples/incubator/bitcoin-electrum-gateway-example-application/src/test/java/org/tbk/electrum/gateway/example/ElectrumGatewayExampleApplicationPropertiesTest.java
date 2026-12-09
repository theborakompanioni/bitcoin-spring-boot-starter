package org.tbk.electrum.gateway.example;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;

import java.time.Duration;
import java.util.Map;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class ElectrumGatewayExampleApplicationPropertiesTest {

    private static Errors validate(ElectrumGatewayExampleApplicationProperties properties) {
        Errors errors = new BeanPropertyBindingResult(properties, "properties");
        properties.validate(properties, errors);
        return errors;
    }

    @Test
    void itShouldApplyDefaultsForMissingDelays() {
        ElectrumGatewayExampleApplicationProperties sut = new ElectrumGatewayExampleApplicationProperties("address", null, null, Map.of());

        Errors errors = validate(sut);

        assertThat(errors.hasErrors(), is(false));
        assertThat(sut.getInitialDelay(), is(Duration.ZERO));
        assertThat(sut.getDelay(), is(Duration.ofMinutes(30)));
    }

    @Test
    void itShouldRejectInvalidDelays() {
        ElectrumGatewayExampleApplicationProperties sut = new ElectrumGatewayExampleApplicationProperties("address",
                Duration.ofSeconds(-1), Duration.ZERO, Map.of());

        Errors errors = validate(sut);

        assertThat(errors.hasFieldErrors("initialDelay"), is(true));
        assertThat(errors.hasFieldErrors("delay"), is(true));
    }
}
