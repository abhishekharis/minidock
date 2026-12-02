package com.coolstuff.minidock.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Orchestrates container lifecycle: registry, cgroup, process launch. All mutators are serialized. */
public class ContainerRuntime {

    private static final long GRACE_SECONDS = 3;

    private final CgroupController cgroups;
    private final ProcessLauncher launcher;
    private final Path logDir;

    private final Map<String, Container> registry = new LinkedHashMap<>();
    private final Map<String, Process> processes = new HashMap<>();
    private final Map<String, Path> cgroupDirs = new HashMap<>();

    public ContainerRuntime(CgroupController cgroups, ProcessLauncher launcher, Path logDir) {
        this.cgroups = cgroups;
        this.launcher = launcher;
        this.logDir = logDir;
    }

    public synchronized Container create(ContainerSpec spec) {
        if (registry.containsKey(spec.id())) {
            throw new ContainerAlreadyExistsException(spec.id());
        }
        Container container = new Container(spec.id(), spec, Instant.now());
        registry.put(spec.id(), container);
        return container;
    }

    public synchronized Container start(String id) {
        Container c = get(id);
        if (c.status() == ContainerStatus.RUNNING) {
            throw new IllegalStateException("container already running: " + id);
        }
        ContainerSpec spec = c.spec();
        // Re-check before any side effect: the directory may have vanished since create().
        if (!Files.isDirectory(spec.rootfs())) {
            throw new IllegalStateException("rootfs does not exist: " + spec.rootfs());
        }
        Path cgroupDir = null;
        Process process = null;
        try {
            Files.createDirectories(logDir);
            // Clear the cgroup left over from a previous run (restart); refuses if pids still live.
            Path previous = cgroupDirs.get(id);
            if (previous != null) {
                cgroups.delete(previous);
                cgroupDirs.remove(id);
            }
            cgroupDir = cgroups.create(spec);
            process = launcher.launch(wrapJoiningCgroup(cgroupDir, NamespaceLauncher.buildCommand(spec)), logFile(id));
            // The wrapper already joined the cgroup before exec; this is a best-effort fallback.
            try {
                cgroups.attach(cgroupDir, process.pid());
            } catch (IOException ignored) {
                // the process may already have joined (or exited); not fatal
            }
        } catch (IOException e) {
            if (process != null) {
                process.destroyForcibly();
            }
            cleanupQuietly(cgroupDir);
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            if (process != null) {
                process.destroyForcibly();
            }
            cleanupQuietly(cgroupDir);
            throw e;
        }
        cgroupDirs.put(id, cgroupDir);
        processes.put(id, process);
        c.setPid(process.pid());
        c.setStatus(ContainerStatus.RUNNING);
        return c;
    }

    public synchronized Container stop(String id) {
        Container c = get(id);
        if (c.status() != ContainerStatus.RUNNING) {
            return c;
        }
        Process p = processes.get(id);
        if (p != null) {
            // Snapshot first: once the parent dies its children are reparented and untraceable.
            List<ProcessHandle> descendants = p.toHandle().descendants().toList();
            killCgroup(cgroupDirs.get(id));
            descendants.forEach(ProcessHandle::destroyForcibly);
            p.destroy();
            try {
                if (!p.waitFor(GRACE_SECONDS, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                    p.waitFor(GRACE_SECONDS, TimeUnit.SECONDS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                p.destroyForcibly();
            }
        }
        processes.remove(id);
        c.setStatus(ContainerStatus.STOPPED);
        return c;
    }

    public synchronized void remove(String id) {
        Container c = get(id);
        if (c.status() == ContainerStatus.RUNNING) {
            throw new IllegalStateException("container is running, stop it first: " + id);
        }
        Path dir = cgroupDirs.get(id);
        try {
            if (dir != null) {
                cgroups.delete(dir);
            }
            Files.deleteIfExists(logFile(id));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        cgroupDirs.remove(id);
        registry.remove(id);
        c.setStatus(ContainerStatus.REMOVED);
    }

    public synchronized List<Container> list() {
        return new ArrayList<>(registry.values());
    }

    public synchronized String logs(String id) {
        get(id);
        Path file = logFile(id);
        try {
            return Files.exists(file) ? Files.readString(file) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Wraps argv in a shell that joins the cgroup before exec, so no work escapes the limits. */
    static List<String> wrapJoiningCgroup(Path cgroupDir, List<String> command) {
        List<String> wrapped = new ArrayList<>(List.of("/bin/sh", "-c", "echo $$ > \"$0\" && exec \"$@\"",
                cgroupDir.resolve("cgroup.procs").toString()));
        wrapped.addAll(command);
        return List.copyOf(wrapped);
    }

    private Container get(String id) {
        Container c = registry.get(id);
        if (c == null) {
            throw new ContainerNotFoundException(id);
        }
        return c;
    }

    private Path logFile(String id) {
        return logDir.resolve(id + ".log");
    }

    /** Best effort: on real cgroup v2 this kills every process in the group (kernel 5.14+). */
    private void killCgroup(Path dir) {
        if (dir == null) {
            return;
        }
        Path kill = dir.resolve("cgroup.kill");
        if (Files.exists(kill)) {
            try {
                Files.writeString(kill, "1");
            } catch (IOException ignored) {
                // fall through to destroyForcibly
            }
        }
    }

    private void cleanupQuietly(Path dir) {
        if (dir == null) {
            return;
        }
        try {
            cgroups.delete(dir);
        } catch (IOException | RuntimeException ignored) {
            // original failure is what matters
        }
    }
}
