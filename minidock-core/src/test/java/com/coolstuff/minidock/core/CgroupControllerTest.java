package com.coolstuff.minidock.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CgroupControllerTest {

    @TempDir
    Path tempCgroupRoot;

    @TempDir
    Path rootfs;

    private ContainerSpec specWithLimits(OptionalLong cpuMaxMicros, OptionalLong memoryLimitBytes) {
        return new ContainerSpec("c1", List.of("/bin/true"), rootfs, cpuMaxMicros, memoryLimitBytes);
    }

    @Test
    void createWritesCpuAndMemoryLimitsWhenPresent() throws IOException {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.of(50_000), OptionalLong.of(104_857_600));
        Path dir = controller.create(spec);
        assertEquals("50000 100000", Files.readString(dir.resolve("cpu.max")).trim());
        assertEquals("104857600", Files.readString(dir.resolve("memory.max")).trim());
    }

    @Test
    void createSkipsLimitFilesWhenAbsent() throws IOException {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.empty(), OptionalLong.empty());
        Path dir = controller.create(spec);
        assertFalse(Files.exists(dir.resolve("cpu.max")));
        assertFalse(Files.exists(dir.resolve("memory.max")));
    }

    @Test
    void createRejectsZeroOrNegativeLimit() {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.of(0), OptionalLong.empty());
        assertThrows(IllegalArgumentException.class, () -> controller.create(spec));
    }

    @Test
    void createRejectsNegativeCpuLimit() {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.of(-1), OptionalLong.empty());
        assertThrows(IllegalArgumentException.class, () -> controller.create(spec));
    }

    // Symmetric to createRejectsZeroOrNegativeLimit above: the plan's Review Focus states the
    // zero/negative rejection generically ("a zero or negative limit value"), not scoped to CPU.
    // A memoryLimitBytes of 0 would OOM-kill the container immediately, which is just as much a
    // footgun as a frozen cpu.max, so it must be rejected the same way.
    @Test
    void createRejectsZeroOrNegativeMemoryLimit() {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.empty(), OptionalLong.of(0));
        assertThrows(IllegalArgumentException.class, () -> controller.create(spec));
    }

    @Test
    void createRejectsNegativeMemoryLimit() {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.empty(), OptionalLong.of(-1));
        assertThrows(IllegalArgumentException.class, () -> controller.create(spec));
    }

    // Guards the validate-before-side-effect ordering: cpuMaxMicros alone is valid here, so a
    // naive "validate cpu, write cpu.max, then validate memory" implementation would leave a
    // half-written cgroup directory behind when the memory check then fails. Nothing on disk
    // -- not even the container's cgroup directory -- may exist once create() has thrown.
    @Test
    void createValidatesBothLimitsBeforeWritingEitherFile() {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        ContainerSpec spec = specWithLimits(OptionalLong.of(50_000), OptionalLong.of(0));
        assertThrows(IllegalArgumentException.class, () -> controller.create(spec));
        assertFalse(Files.exists(tempCgroupRoot.resolve(spec.id())));
    }

    @Test
    void createFailsOnDuplicateIdWithoutTouchingExistingDir() throws IOException {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        Path dir = controller.create(specWithLimits(OptionalLong.of(50_000), OptionalLong.empty()));
        assertThrows(java.nio.file.FileAlreadyExistsException.class,
                () -> controller.create(specWithLimits(OptionalLong.of(70_000), OptionalLong.empty())));
        assertEquals("50000 100000", Files.readString(dir.resolve("cpu.max")).trim());
    }

    private ContainerSpec specWithNoLimits() {
        return specWithLimits(OptionalLong.empty(), OptionalLong.empty());
    }

    @Test
    void attachAppendsPidToProcsFile() throws IOException {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        Path dir = controller.create(specWithNoLimits());
        controller.attach(dir, 12345);
        assertEquals("12345", Files.readString(dir.resolve("cgroup.procs")).trim());
    }

    @Test
    void deleteRemovesTheDirectoryWhenNoLivePidIsAttached() throws IOException {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        Path dir = controller.create(specWithNoLimits());
        controller.delete(dir);
        assertFalse(Files.exists(dir));
    }

    @Test
    void deleteThrowsWhenALivePidIsStillAttached() throws IOException {
        CgroupController controller = new CgroupController(tempCgroupRoot);
        Path dir = controller.create(specWithNoLimits());
        controller.attach(dir, ProcessHandle.current().pid());
        assertThrows(IllegalStateException.class, () -> controller.delete(dir));
        assertTrue(Files.exists(dir));
    }
}
