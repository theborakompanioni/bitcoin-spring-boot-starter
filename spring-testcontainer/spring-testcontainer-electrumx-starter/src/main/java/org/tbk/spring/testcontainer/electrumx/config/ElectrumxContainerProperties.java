package org.tbk.spring.testcontainer.electrumx.config;

import com.google.common.collect.ImmutableMap;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;
import org.tbk.spring.testcontainer.core.AbstractContainerProperties;
import org.testcontainers.utility.DockerImageName;

import java.util.Collections;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = false)
@ConfigurationProperties(
        prefix = "org.tbk.spring.testcontainer.electrumx",
        ignoreUnknownFields = false
)
public class ElectrumxContainerProperties extends AbstractContainerProperties implements Validator {

    // currently only the image from "lukechilds" is supported
    private static final String DEFAULT_DOCKER_IMAGE_NAME = "lukechilds/electrumx:v1.18.0@sha256:c7e630b2ab68545a43907724d9e8b80b105c253ee9794bfa0658ada031a0d22d";
    private static final DockerImageName defaultDockerImageName = DockerImageName.parse(DEFAULT_DOCKER_IMAGE_NAME);

    private static final Map<String, String> defaultEnvironment = ImmutableMap.<String, String>builder()
            .put("COIN", "Bitcoin")
            .put("NET", "regtest")
            .put("PEER_DISCOVERY", "self")
            .put("PEER_ANNOUNCE", "")
            // "lowered maximum sessions from 1,000 to 674 because your open file limit is 1,024"
            .put("MAX_SESSIONS", "250")
            // set daemon poll intervals to support tests
            // more info on https://github.com/spesmilo/electrumx/issues/309#issuecomment-3815878015 (last checked 2026-01-30)
            // somehow electrum address notifications does not work if these values are too low.
            // if you are unsure, try setting it to e.g. >=5s and see tests fail with electrum >=v0.18.0
            // **note**: this does not happen with v0.16.0
            .put("DAEMON_POLL_INTERVAL_BLOCKS", "100")
            .put("DAEMON_POLL_INTERVAL_MEMPOOL", "100")
            .put("COST_SOFT_LIMIT", "0")
            .put("COST_HARD_LIMIT", "0")
            .build();
    /**
     * Specify the user to use on for RPC connections to bitcoind.
     */
    private String rpcuser;

    /**
     * Specify the password to use on for RPC connections to bitcoind.
     */
    private String rpcpass;

    /**
     * Specify the host to use on for RPC connections to bitcoind.
     */
    private String rpchost;

    /**
     * Specify the port to use on for RPC connections to bitcoind.
     */
    private Integer rpcport;

    public ElectrumxContainerProperties() {
        super(defaultDockerImageName, Collections.emptyList(), defaultEnvironment);
    }

    @Override
    public boolean supports(Class<?> clazz) {
        return clazz == ElectrumxContainerProperties.class;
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
        ElectrumxContainerProperties properties = (ElectrumxContainerProperties) target;

        String rpcuserValue = properties.getRpcuser();
        if (rpcuserValue == null) {
            String errorMessage = "'rpcuser' must not be null";
            errors.rejectValue("rpcuser", "rpcuser.invalid", errorMessage);
        } else if (rpcuserValue.isBlank()) {
            String errorMessage = "'rpcuser' must not be empty";
            errors.rejectValue("rpcuser", "rpcuser.invalid", errorMessage);
        } else if (containsWhitespaces(rpcuserValue)) {
            String errorMessage = String.format("'rpcuser' must not contain whitespaces - unsupported value: '%s'", rpcuserValue);
            errors.rejectValue("rpcuser", "rpcuser.unsupported", errorMessage);
        }

        String rpcpasswordValue = properties.getRpcpass();
        if (rpcpasswordValue == null) {
            String errorMessage = "'rpcpass' must not be null";
            errors.rejectValue("rpcpass", "rpcpass.invalid", errorMessage);
        } else if (rpcpasswordValue.isBlank()) {
            String errorMessage = "'rpcpass' must not be empty";
            errors.rejectValue("rpcpass", "rpcpass.invalid", errorMessage);
        } else if (containsWhitespaces(rpcpasswordValue)) {
            String errorMessage = "'rpcpass' must not contain whitespaces - unsupported value";
            errors.rejectValue("rpcpass", "rpcpass.unsupported", errorMessage);
        }

        String rpchostValue = properties.getRpchost();
        if (rpchostValue == null) {
            String errorMessage = "'rpchost' must not be null";
            errors.rejectValue("rpchost", "rpchost.invalid", errorMessage);
        } else if (rpchostValue.isBlank()) {
            String errorMessage = "'rpchost' must not be empty";
            errors.rejectValue("rpchost", "rpchost.invalid", errorMessage);
        } else if (containsWhitespaces(rpchostValue)) {
            String errorMessage = "'rpchost' must not contain whitespaces - unsupported value";
            errors.rejectValue("rpchost", "rpchost.unsupported", errorMessage);
        }


        Map<String, String> environment = properties.getEnvironment();

        String daemonUrlEnvValue = environment.get("DAEMON_URL");
        if (daemonUrlEnvValue != null) {
            String errorMessage = "'DAEMON_URL' env var is not allowed";
            errors.rejectValue("environment", "environment.invalid", errorMessage);
        }
    }
}

