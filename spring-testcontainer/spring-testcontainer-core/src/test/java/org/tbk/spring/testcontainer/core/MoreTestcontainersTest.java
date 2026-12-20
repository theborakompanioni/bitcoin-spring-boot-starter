package org.tbk.spring.testcontainer.core;

import com.github.dockerjava.api.command.CreateContainerCmd;
import org.junit.jupiter.api.Test;
import org.testcontainers.utility.DockerImageName;

import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MoreTestcontainersTest {

    @Test
    void itShouldKeepAllValidCharsInContainerName() {
        CreateContainerCmd cmd = mock(CreateContainerCmd.class);

        MoreTestcontainers.cmdModifiers().withName("electrum-daemon-10_Az09").accept(cmd);

        verify(cmd).withName("tbk-testcontainer-electrum-daemon-10_Az09");
    }

    @Test
    void itShouldRemoveIllegalCharsFromContainerName() {
        CreateContainerCmd cmd = mock(CreateContainerCmd.class);

        MoreTestcontainers.cmdModifiers().withName("lnd/lnd:v0.18.0").accept(cmd);

        verify(cmd).withName("tbk-testcontainer-lndlndv0180");
    }

    @Test
    void itShouldRejectNameWithoutValidChars() {
        assertThrows(IllegalArgumentException.class, () -> MoreTestcontainers.cmdModifiers().withName("/:."));
    }

    @Test
    void itShouldBuildContainerNameFromImageAndOwner() {
        DockerImageName image = DockerImageName.parse("lightninglabs/lnd:v0.18.0");
        Object owner = new Object();

        String name = MoreTestcontainers.buildContainerName(image, owner);

        assertThat(name, is("lightninglabs-lnd-" + Integer.toHexString(System.identityHashCode(owner))));
        assertThat(MoreTestcontainers.buildContainerName(image, new Object()), is(not(name)));
    }

    @Test
    void itShouldAppendUserCommandsWithoutPredefinedOptions() {
        List<String> predefined = List.of("--alias=tbk", "--noseedbackup", "--rpclisten=0.0.0.0:10009");
        List<String> user = List.of("--alias=user", "--noseedbackup=1", "--rpclisten", "--color=#000000", "--debug", "--a=b=c");

        List<String> commands = MoreTestcontainers.appendUserCommands("--", predefined, user);

        assertThat(commands, is(List.of("--alias=tbk", "--noseedbackup", "--rpclisten=0.0.0.0:10009",
                "--color=#000000", "--debug", "--a=b=c")));
    }

    @Test
    void itShouldSkipUserCommandsWithoutOptionPrefix() {
        List<String> commands = MoreTestcontainers.appendUserCommands("--", List.of("--alias=tbk"), List.of("-alias=1", "alias", "--", "--ali"));

        assertThat(commands, is(List.of("--alias=tbk", "--", "--ali")));
    }

    @Test
    void itShouldTreatLongerPrefixAsPartOfOptionName() {
        List<String> commands = MoreTestcontainers.appendUserCommands("-", List.of("-rpcport=18443"), List.of("--rpcport=1", "-rpcport=2"));

        assertThat(commands, is(List.of("-rpcport=18443", "--rpcport=1")));
    }
}
