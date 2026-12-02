package com.coolstuff.minidock.core;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContainerSpecTest {

    @TempDir
    Path existingRootfs;

    @Test
    void emptyCommandIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new ContainerSpec("c1", List.of(), existingRootfs, OptionalLong.empty(), OptionalLong.empty()));
    }

    @Test
    void pathLikeOrBlankIdsAreRejected() {
        for (String bad : new String[] {"", "../x", "a/b", ".hidden", "a..b", "with space"}) {
            assertThrows(IllegalArgumentException.class,
                () -> new ContainerSpec(bad, List.of("/bin/sh"), existingRootfs, OptionalLong.empty(), OptionalLong.empty()),
                bad);
        }
    }

    @Test
    void nonExistentRootfsIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new ContainerSpec("c1", List.of("/bin/sh"), Path.of("/does/not/exist"), OptionalLong.empty(), OptionalLong.empty()));
    }

    @Test
    void relativeRootfsIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new ContainerSpec("c1", List.of("/bin/sh"), Path.of("."), OptionalLong.empty(), OptionalLong.empty()));
    }
}
