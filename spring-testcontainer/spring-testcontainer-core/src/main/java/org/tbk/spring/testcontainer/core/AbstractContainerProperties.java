package org.tbk.spring.testcontainer.core;

import com.google.common.base.CharMatcher;
import com.google.common.base.Strings;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import org.springframework.validation.Errors;
import org.testcontainers.utility.DockerImageName;

import org.jspecify.annotations.Nullable;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.google.common.base.MoreObjects.firstNonNull;

public abstract class AbstractContainerProperties implements ContainerProperties {

    private final List<String> reservedCommands;

    private final Map<String, String> defaultEnvironment;

    @Nullable
    private DockerImageName defaultImage;

    private boolean enabled;

    private String image;

    private List<String> commands;

    private List<Integer> exposedPorts;

    private Map<String, String> environment;

    @Nullable
    private Duration startupTimeout;

    protected AbstractContainerProperties() {
        this(null, Collections.emptyList());
    }

    protected AbstractContainerProperties(@Nullable DockerImageName defaultImage) {
        this(defaultImage, Collections.emptyList());
    }

    protected AbstractContainerProperties(@Nullable DockerImageName defaultImage, List<String> reservedCommands) {
        this(defaultImage, reservedCommands, Collections.emptyMap());
    }

    protected AbstractContainerProperties(@Nullable DockerImageName defaultImage,
                                          List<String> reservedCommands,
                                          Map<String, String> defaultEnvironment) {
        this(defaultImage, reservedCommands, defaultEnvironment, null);
    }

    protected AbstractContainerProperties(@Nullable DockerImageName defaultImage,
                                          List<String> reservedCommands,
                                          Map<String, String> defaultEnvironment,
                                          @Nullable Duration defaultStartupTimeout) {
        this.defaultImage = defaultImage;
        this.reservedCommands = ImmutableList.copyOf(reservedCommands);
        this.defaultEnvironment = ImmutableMap.copyOf(defaultEnvironment);
        this.startupTimeout = defaultStartupTimeout;
    }

    @Override
    public final boolean isEnabled() {
        return enabled;
    }

    @Override
    public final Optional<DockerImageName> getImage() {
        return Optional.ofNullable(image)
                .map(DockerImageName::parse)
                .or(this::getDefaultImage);
    }

    @Override
    public final Optional<Duration> getStartupTimeout() {
        return Optional.ofNullable(startupTimeout);
    }

    @Override
    public final Optional<DockerImageName> getDefaultImage() {
        return Optional.ofNullable(defaultImage);
    }

    @Override
    public final List<String> getReservedCommands() {
        return this.reservedCommands;
    }

    @Override
    public final Map<String, String> getDefaultEnvironment() {
        return this.defaultEnvironment;
    }

    @Override
    public final List<String> getCommands() {
        return ImmutableList.copyOf(firstNonNull(this.commands, Collections.emptyList()));
    }

    @Override
    public final List<Integer> getExposedPorts() {
        return ImmutableList.copyOf(firstNonNull(this.exposedPorts, Collections.emptyList()));
    }

    @Override
    public final Map<String, String> getEnvironment() {
        return ImmutableMap.copyOf(firstNonNull(this.environment, Collections.emptyMap()));
    }

    /**
     * Find the value of a command option, e.g. "-rpcport=18443" or "--grpc-port=19935".
     * Only exact option names are matched, e.g. key "dns" will not match "-dnsseed=1".
     *
     * @param optionPrefix the prefix of options, e.g. "-" or "--"
     * @param key          the name of the option without prefix
     * @return the value of the option, an empty string if the option has no value, or empty if not present
     */
    protected final Optional<String> findCommandValueByKey(String optionPrefix, String key) {
        String option = optionPrefix + key;
        return this.getCommands().stream()
                .filter(it -> it.equals(option) || it.startsWith(option + "="))
                .map(it -> it.length() == option.length() ? "" : it.substring(option.length() + 1))
                .findFirst();
    }

    /**
     * Testcontainers splits commands on whitespaces - values that are part of a command must not contain any.
     */
    protected static boolean containsWhitespaces(String value) {
        return CharMatcher.whitespace().matchesAnyOf(value);
    }

    /**
     * Rejects reserved, empty and malformed commands (without option prefix or with whitespaces).
     *
     * @param optionPrefix the prefix of options, e.g. "-" or "--"
     */
    protected final void validateCommands(Errors errors, String optionPrefix) {
        this.getReservedCommands().stream()
                .filter(key -> findCommandValueByKey(optionPrefix, key).isPresent())
                .forEach(key -> errors.rejectValue("commands", "commands.reserved",
                        String.format("'commands' entry must not contain key '%s'", key)));

        for (String command : this.getCommands()) {
            if (Strings.isNullOrEmpty(command)) {
                errors.rejectValue("commands", "commands.invalid", "'commands' entry must not be empty");
                continue;
            }
            if (!command.startsWith(optionPrefix)) {
                errors.rejectValue("commands", "commands.invalid", String.format(
                        "'commands' entry must start with '%s': invalid value: '%s'", optionPrefix, command));
            }
            if (containsWhitespaces(command)) {
                errors.rejectValue("commands", "commands.unsupported", String.format(
                        "'commands' entry must not contain whitespaces: unsupported value: '%s'", command));
            }
        }
    }

    /**
     * Rejects a blank rpc user or one with whitespaces.
     */
    protected static void validateRpcUser(Errors errors, String field, @Nullable String value) {
        if (value == null) {
            return;
        }
        if (value.isBlank()) {
            errors.rejectValue(field, "rpcuser.invalid", String.format("'%s' must not be empty", field));
        } else if (containsWhitespaces(value)) {
            errors.rejectValue(field, "rpcuser.unsupported", String.format(
                    "'%s' must not contain whitespaces - unsupported value: '%s'", field, value));
        }
    }

    /**
     * Rejects a blank rpc password or one with whitespaces - without revealing the value.
     */
    protected static void validateRpcPassword(Errors errors, String field, @Nullable String value) {
        if (value == null) {
            return;
        }
        if (value.isBlank()) {
            errors.rejectValue(field, "rpcpassword.invalid", String.format("'%s' must not be empty", field));
        } else if (containsWhitespaces(value)) {
            errors.rejectValue(field, "rpcpassword.unsupported", String.format(
                    "'%s' must not contain whitespaces - unsupported value", field));
        }
    }

    public Map<String, String> getEnvironmentWithDefaults() {
        return ImmutableMap.<String, String>builder()
                .putAll(this.getDefaultEnvironment())
                .putAll(firstNonNull(this.environment, Collections.emptyMap()))
                .buildKeepingLast();
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public void setDefaultImage(DockerImageName defaultImage) {
        this.defaultImage = defaultImage;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public void setStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
    }

    public void setCommands(List<String> commands) {
        this.commands = ImmutableList.copyOf(firstNonNull(commands, Collections.emptyList()));
    }

    public void setExposedPorts(List<Integer> exposedPorts) {
        this.exposedPorts = ImmutableList.copyOf(firstNonNull(exposedPorts, Collections.emptyList()));
    }

    public void setEnvironment(Map<String, String> environment) {
        this.environment = ImmutableMap.copyOf(firstNonNull(environment, Collections.emptyMap()));
    }
}

