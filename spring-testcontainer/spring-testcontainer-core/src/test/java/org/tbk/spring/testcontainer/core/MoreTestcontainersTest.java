package org.tbk.spring.testcontainer.core;

import com.github.dockerjava.api.command.CreateContainerCmd;
import org.junit.jupiter.api.Test;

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
}
