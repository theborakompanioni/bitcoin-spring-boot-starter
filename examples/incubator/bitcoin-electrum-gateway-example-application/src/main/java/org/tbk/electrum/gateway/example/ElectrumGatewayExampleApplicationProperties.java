package org.tbk.electrum.gateway.example;

import com.google.common.base.Strings;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import static java.util.Objects.requireNonNullElse;
import static java.util.Objects.requireNonNullElseGet;

@ConfigurationProperties(prefix = "my.application")
@Getter
@AllArgsConstructor(onConstructor = @__(@ConstructorBinding))
public class ElectrumGatewayExampleApplicationProperties implements Validator {

    private static final Duration DEFAULT_INITIAL_DELAY = Duration.ZERO;

    private static final Duration DEFAULT_DELAY = Duration.ofMinutes(30);

    private String destinationAddress;

    private Duration initialDelay;

    private Duration delay;

    private Map<String, WalletEntry> wallets;

    public Duration getInitialDelay() {
        return requireNonNullElse(initialDelay, DEFAULT_INITIAL_DELAY);
    }

    public Duration getDelay() {
        return requireNonNullElse(delay, DEFAULT_DELAY);
    }

    public Map<String, WalletEntry> getWallets() {
        return Collections.unmodifiableMap(requireNonNullElseGet(wallets, Collections::emptyMap));
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return clazz == ElectrumGatewayExampleApplicationProperties.class;
    }

    @Override
    public void validate(Object target, Errors errors) {
        ElectrumGatewayExampleApplicationProperties properties = (ElectrumGatewayExampleApplicationProperties) target;

        if (Strings.isNullOrEmpty(properties.getDestinationAddress())) {
            String errorMessage = String.format("'destinationAddress' must not be empty - invalid value: %s", properties.getDestinationAddress());
            errors.rejectValue("destinationAddress", "destinationAddress.invalid", errorMessage);
        }

        if (properties.getInitialDelay().isNegative()) {
            String errorMessage = String.format("'initialDelay' must not be less than zero - invalid value: %s", properties.getInitialDelay());
            errors.rejectValue("initialDelay", "initialDelay.invalid", errorMessage);
        }
        if (properties.getDelay().isNegative() || properties.getDelay().isZero()) {
            String errorMessage = String.format("'delay' must not be less than or equal to zero - invalid value: %s", properties.getDelay());
            errors.rejectValue("delay", "delay.invalid", errorMessage);
        }
    }

    @Getter
    @AllArgsConstructor(onConstructor = @__(@ConstructorBinding))
    public static class WalletEntry {
        @NonNull
        String walletPath;

        String password;

        Integer gapLimit;

        public Optional<String> getPassword() {
            return Optional.ofNullable(password);
        }

        public Optional<Integer> getGapLimit() {
            return Optional.ofNullable(gapLimit);
        }
    }
}
