package com.coolstuff.minidock.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NamespaceLauncherCommandTest {

    @TempDir
    Path rootfs;

    @Test
    void buildCommandProducesExactUnshareChrootArgv() {
        ContainerSpec spec = new ContainerSpec("c1", List.of("/bin/sh"), rootfs,
                OptionalLong.empty(), OptionalLong.empty());
        assertEquals(List.of(
                "unshare", "--mount", "--uts", "--ipc", "--pid", "--net", "--fork", "--mount-proc",
                "chroot", rootfs.toString(), "/bin/sh"),
                NamespaceLauncher.buildCommand(spec));
    }

    @Test
    void buildCommandPreservesMultiArgCommands() {
        ContainerSpec spec = new ContainerSpec("c1", List.of("/bin/sh", "-c", "echo hi"), rootfs,
                OptionalLong.empty(), OptionalLong.empty());
        List<String> argv = NamespaceLauncher.buildCommand(spec);
        assertEquals(List.of("/bin/sh", "-c", "echo hi"), argv.subList(argv.size() - 3, argv.size()));
    }
}
