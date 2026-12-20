package org.tbk.electrum.model;

import lombok.*;

import java.util.Optional;

@Value
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Version {
    public static Version from(String version) {
        return new Version(version, SemanticVersion.tryParse(version).orElse(null));
    }

    @NonNull
    String version;

    SemanticVersion semanticVersion;

    public Optional<SemanticVersion> getSemanticVersion() {
        return Optional.ofNullable(this.semanticVersion);
    }
}
