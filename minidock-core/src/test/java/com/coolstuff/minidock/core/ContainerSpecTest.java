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
    void nonExistentRootfsIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new ContainerSpec("c1", List.of("/bin/sh"), Path.of("/does/not/exist"), OptionalLong.empty(), OptionalLong.empty()));
    }
}
