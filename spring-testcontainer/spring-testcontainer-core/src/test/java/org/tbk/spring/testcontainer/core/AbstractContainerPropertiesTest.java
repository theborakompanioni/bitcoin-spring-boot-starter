package org.tbk.spring.testcontainer.core;

import org.junit.jupiter.api.Test;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class AbstractContainerPropertiesTest {

    private static final class TestContainerProperties extends AbstractContainerProperties {
        TestContainerProperties() {
            super(DockerImageName.parse("test/default:1"), List.of(), Map.of("DEFAULT", "default", "OVERRIDE", "default"));
        }

        @Override
        public Optional<String> getCommandValueByKey(String key) {
            return findCommandValueByKey("-", key);
        }
    }

    @Test
    void itShouldFindCommandValueByExactKey() {
        TestContainerProperties sut = new TestContainerProperties();
        sut.setCommands(List.of("-dnsseed=1", "-signetchallenge=51", "-testnet4", "-txindex", "-rpcbind=0.0.0.0", "-uacomment=a=b"));

        // options that start with the name of another option must not match
        assertThat(sut.getCommandValueByKey("dns"), is(Optional.empty()));
        assertThat(sut.getCommandValueByKey("signet"), is(Optional.empty()));
        assertThat(sut.getCommandValueByKey("testnet"), is(Optional.empty()));

        assertThat(sut.getCommandValueByKey("dnsseed"), is(Optional.of("1")));
        assertThat(sut.getCommandValueByKey("signetchallenge"), is(Optional.of("51")));
        assertThat(sut.getCommandValueByKey("testnet4"), is(Optional.of("")));
        assertThat(sut.getCommandValueByKey("txindex"), is(Optional.of("")));
        assertThat(sut.getCommandValueByKey("rpcbind"), is(Optional.of("0.0.0.0")));
        assertThat(sut.getCommandValueByKey("uacomment"), is(Optional.of("a=b")));
        assertThat(sut.getCommandValueByKey("missing"), is(Optional.empty()));
    }

    @Test
    void itShouldPreferUserImageOverDefaultImage() {
        TestContainerProperties sut = new TestContainerProperties();
        assertThat(sut.getImage(), is(Optional.of(DockerImageName.parse("test/default:1"))));

        sut.setImage("test/custom:2");
        assertThat(sut.getImage(), is(Optional.of(DockerImageName.parse("test/custom:2"))));
    }

    @Test
    void itShouldMergeEnvironmentWithDefaults() {
        TestContainerProperties sut = new TestContainerProperties();
        sut.setEnvironment(Map.of("OVERRIDE", "user", "USER", "user"));

        assertThat(sut.getEnvironmentWithDefaults(), is(Map.of(
                "DEFAULT", "default",
                "OVERRIDE", "user",
                "USER", "user"
        )));
    }
}
