package org.tbk.spring.testcontainer.tor.config;

import com.google.common.collect.ImmutableMap;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;
import org.tbk.spring.testcontainer.core.AbstractContainerProperties;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = false)
@ConfigurationProperties(
        prefix = "org.tbk.spring.testcontainer.tor",
        ignoreUnknownFields = false
)
public class TorContainerProperties extends AbstractContainerProperties implements Validator {

    // currently only the image from "btcpayserver" is supported
    private static final String DEFAULT_DOCKER_IMAGE_NAME = "btcpayserver/tor:0.4.9.18-1@sha256:586b9f83c03a7aff13d6be894bae8f6fbea4967a9c4322374886125db18560ec";
    private static final DockerImageName defaultDockerImageName = DockerImageName.parse(DEFAULT_DOCKER_IMAGE_NAME);

    private static final Map<String, String> defaultEnvironment = ImmutableMap.<String, String>builder()
            .put("TOR_EXTRA_ARGS", "")
            .build();

    private static final Duration DEFAULT_STARTUP_TIMEOUT = Duration.ofMinutes(5);

    private Map<String, HiddenServiceDefinition> hiddenServices;

    public TorContainerProperties() {
        super(defaultDockerImageName, Collections.emptyList(), defaultEnvironment, DEFAULT_STARTUP_TIMEOUT);
    }

    public Map<String, HiddenServiceDefinition> getHiddenServices() {
        return hiddenServices == null ? Collections.emptyMap() : ImmutableMap.copyOf(hiddenServices);
    }

    public List<Integer> getHiddenServiceHostPorts() {
        return getHiddenServices().values().stream()
                .map(HiddenServiceDefinition::getHostPort)
                .toList();
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return clazz == TorContainerProperties.class;
    }

    /**
     * Validate the container properties.
     *
     * <p>Keep in mind that Testcontainers splits commands on whitespaces.
     * This means, every property that is part of a command, must not contain whitespaces.
     * {@inheritDoc}
     */
    @Override
    public void validate(Object target, Errors errors) {
        TorContainerProperties properties = (TorContainerProperties) target;

        properties.getHiddenServices().forEach((key, value) -> {
            errors.pushNestedPath("hiddenServices[%s]".formatted(key));
            ValidationUtils.invokeValidator(value, value, errors);
            errors.popNestedPath();
        });
    }

    @Data
    public static class HiddenServiceDefinition implements Validator {
        private int virtualPort;
        private int hostPort;

        @Override
        public boolean supports(Class<?> clazz) {
            return clazz == HiddenServiceDefinition.class;
        }

        @Override
        public void validate(Object target, Errors errors) {
            HiddenServiceDefinition properties = (HiddenServiceDefinition) target;

            if (properties.virtualPort <= 0) {
                String errorMessage = String.format("'virtualPort' must be a positive integer - got: %d", properties.virtualPort);
                errors.rejectValue("virtualPort", "virtualPort.invalid", errorMessage);
            }

            if (properties.hostPort <= 0) {
                String errorMessage = String.format("'hostPort' must be a positive integer - got: %d", properties.hostPort);
                errors.rejectValue("hostPort", "hostPort.invalid", errorMessage);
            }
        }
    }
}

