package com.coolstuff.minidock.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ContainerRuntimeTest {

    @TempDir
    Path cgroupRoot;

    @TempDir
    Path logDir;

    @TempDir
    Path rootfs;

    final List<List<String>> launched = new ArrayList<>();
    ContainerRuntime runtime;
    ContainerSpec specA;

    /** Fake that ignores the real argv and starts a process needing no root. */
    private Process fakeLaunch(List<String> command, Path logFile) throws IOException {
        launched.add(command);
        Files.writeString(logFile, "hello from fake\n");
        return new ProcessBuilder("/bin/sleep", "30").start();
    }

    @BeforeEach
    void setUp() {
        runtime = new ContainerRuntime(new CgroupController(cgroupRoot), this::fakeLaunch, logDir);
        specA = new ContainerSpec("a", List.of("/bin/sh"), rootfs, OptionalLong.empty(), OptionalLong.empty());
    }

    @Test
    void createRegistersContainerInCreatedState() {
        Container c = runtime.create(specA);
        assertEquals(ContainerStatus.CREATED, c.status());
        assertEquals("a", c.id());
        assertEquals(1, runtime.list().size());
    }

    @Test
    void createWithDuplicateIdThrows() {
        Container first = runtime.create(specA);
        assertThrows(ContainerAlreadyExistsException.class, () -> runtime.create(specA));
        assertEquals(1, runtime.list().size());
        assertTrue(runtime.list().get(0) == first);
    }

    @Test
    void duplicateCreateDoesNotDisturbCgroupDirOfRunningContainer() throws IOException {
        ContainerSpec limited = new ContainerSpec("a", List.of("/bin/sh"), rootfs, OptionalLong.of(50_000), OptionalLong.empty());
        runtime.create(limited);
        runtime.start("a");
        Path cpuMax = cgroupRoot.resolve("a").resolve("cpu.max");
        assertEquals("50000 100000", Files.readString(cpuMax).trim());
        ContainerSpec other = new ContainerSpec("a", List.of("/bin/sh"), rootfs, OptionalLong.of(70_000), OptionalLong.empty());
        assertThrows(ContainerAlreadyExistsException.class, () -> runtime.create(other));
        assertEquals("50000 100000", Files.readString(cpuMax).trim());
        runtime.stop("a");
    }

    @Test
    void startLaunchesUnshareCommandAttachesPidAndMarksRunning() throws IOException {
        runtime.create(specA);
        Container c = runtime.start("a");
        assertEquals(ContainerStatus.RUNNING, c.status());
        assertTrue(c.pid() > 0);
        assertEquals(ContainerRuntime.wrapJoiningCgroup(cgroupRoot.resolve("a"), NamespaceLauncher.buildCommand(specA)),
                launched.get(0));
        assertEquals(List.of("/bin/sh", "-c", "echo $$ > \"$0\" && exec \"$@\"",
                cgroupRoot.resolve("a").resolve("cgroup.procs").toString()), launched.get(0).subList(0, 4));
        assertEquals(Long.toString(c.pid()), Files.readString(cgroupRoot.resolve("a").resolve("cgroup.procs")).trim());
        runtime.stop("a");
    }

    @Test
    void startFailsBeforeCreatingCgroupWhenRootfsVanished() throws IOException {
        Path gone = Files.createDirectory(rootfs.resolve("tmpfs"));
        ContainerSpec spec = new ContainerSpec("b", List.of("/bin/sh"), gone, OptionalLong.empty(), OptionalLong.empty());
        runtime.create(spec);
        Files.delete(gone);
        assertThrows(IllegalStateException.class, () -> runtime.start("b"));
        assertFalse(Files.exists(cgroupRoot.resolve("b")));
        assertTrue(launched.isEmpty());
        assertEquals(ContainerStatus.CREATED, runtime.list().get(0).status());
    }

    @Test
    void startOnRunningContainerThrows() {
        runtime.create(specA);
        runtime.start("a");
        assertThrows(IllegalStateException.class, () -> runtime.start("a"));
        runtime.stop("a");
    }

    @Test
    void removeWhileRunningThrows() {
        runtime.create(specA);
        runtime.start(specA.id());
        assertThrows(IllegalStateException.class, () -> runtime.remove(specA.id()));
        assertEquals(1, runtime.list().size());
        runtime.stop("a");
    }

    @Test
    void stopKillsProcessAndMarksStopped() {
        runtime.create(specA);
        Container c = runtime.start("a");
        long pid = c.pid();
        Container stopped = runtime.stop("a");
        assertEquals(ContainerStatus.STOPPED, stopped.status());
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false));
    }

    @Test
    void stopWhenAlreadyStoppedIsANoOp() {
        runtime.create(specA);
        runtime.start(specA.id());
        runtime.stop(specA.id());
        assertDoesNotThrow(() -> runtime.stop(specA.id()));
    }

    @Test
    void stoppedContainerCanBeRestarted() {
        runtime.create(specA);
        runtime.start("a");
        runtime.stop("a");
        assertEquals(ContainerStatus.RUNNING, runtime.start("a").status());
        runtime.stop("a");
    }

    @Test
    void removeStoppedContainerDeletesCgroupAndRegistryEntry() {
        runtime.create(specA);
        runtime.start("a");
        runtime.stop("a");
        runtime.remove("a");
        assertTrue(runtime.list().isEmpty());
        assertFalse(Files.exists(cgroupRoot.resolve("a")));
    }

    @Test
    void removeCreatedNeverStartedContainerWorks() {
        runtime.create(specA);
        runtime.remove("a");
        assertTrue(runtime.list().isEmpty());
    }

    @Test
    void operationsOnUnknownIdThrowContainerNotFoundException() {
        assertThrows(ContainerNotFoundException.class, () -> runtime.start("ghost"));
        assertThrows(ContainerNotFoundException.class, () -> runtime.stop("ghost"));
        assertThrows(ContainerNotFoundException.class, () -> runtime.remove("ghost"));
        assertThrows(ContainerNotFoundException.class, () -> runtime.logs("ghost"));
    }

    @Test
    void logsReturnsCapturedOutput() {
        runtime.create(specA);
        runtime.start("a");
        assertTrue(runtime.logs("a").contains("hello from fake"));
        runtime.stop("a");
    }

    @Test
    void logsOfNeverStartedContainerIsEmpty() {
        runtime.create(specA);
        assertEquals("", runtime.logs("a"));
    }

    @Test
    void logsAfterRemoveThrowsContainerNotFoundException() {
        runtime.create(specA);
        runtime.start(specA.id());
        runtime.stop(specA.id());
        runtime.remove(specA.id());
        assertThrows(ContainerNotFoundException.class, () -> runtime.logs(specA.id()));
    }

    @Test
    void failedLaunchLeavesNoCgroupAndStatusUnchanged() {
        ContainerRuntime failing = new ContainerRuntime(new CgroupController(cgroupRoot),
                (cmd, log) -> { throw new IOException("boom"); }, logDir);
        failing.create(specA);
        assertThrows(java.io.UncheckedIOException.class, () -> failing.start("a"));
        assertFalse(Files.exists(cgroupRoot.resolve("a")));
        assertEquals(ContainerStatus.CREATED, failing.list().get(0).status());
    }

    @Test
    void stopKillsGrandchildren() throws Exception {
        ContainerRuntime tree = new ContainerRuntime(new CgroupController(cgroupRoot), (cmd, log) ->
                new ProcessBuilder("/bin/sh", "-c", "sleep 30 & wait").start(), logDir);
        tree.create(specA);
        Container c = tree.start("a");
        ProcessHandle parent = ProcessHandle.of(c.pid()).orElseThrow();
        List<ProcessHandle> kids = List.of();
        for (int i = 0; i < 100 && kids.isEmpty(); i++) {
            kids = parent.descendants().toList();
            Thread.sleep(50);
        }
        assertFalse(kids.isEmpty());
        tree.stop("a");
        for (ProcessHandle k : kids) {
            for (int i = 0; i < 100 && k.isAlive(); i++) {
                Thread.sleep(50);
            }
            assertFalse(k.isAlive());
        }
    }

    @Test
    void repeatedRestartCyclesLeaveNoOrphanedCgroup() {
        runtime.create(specA);
        runtime.start("a");
        runtime.stop("a");
        runtime.start("a");
        runtime.stop("a");
        runtime.remove("a");
        assertFalse(Files.exists(cgroupRoot.resolve("a")));
    }

    @Test
    void failedCgroupDeleteOnRestartKeepsMapEntry() throws Exception {
        runtime.create(specA);
        runtime.start("a");
        runtime.stop("a");
        // A live pid in cgroup.procs makes delete refuse, simulating a cgroup that cannot be deleted yet.
        Path procs = cgroupRoot.resolve("a").resolve("cgroup.procs");
        Files.writeString(procs, ProcessHandle.current().pid() + "\n");
        assertThrows(IllegalStateException.class, () -> runtime.start("a"));
        // Entry was retained, so once the pid is gone the next start cleans up and succeeds.
        Files.writeString(procs, "");
        assertEquals(ContainerStatus.RUNNING, runtime.start("a").status());
        runtime.stop("a");
    }
}
